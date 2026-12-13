package com.example.telemetry.store;

import com.example.telemetry.model.DashboardResponse;
import com.example.telemetry.model.ErrorPageResponse;
import com.example.telemetry.model.FeatureExecutionSummary;
import com.example.telemetry.model.FeatureSummaryPageResponse;
import com.example.telemetry.model.Severity;
import com.example.telemetry.model.TelemetryEvent;
import com.example.telemetry.model.TopUserCount;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * PostgreSQL-backed event store using JSONB metadata and targeted B-tree/GIN indexes.
 */
@Slf4j
@Repository
@RequiredArgsConstructor
@ConditionalOnProperty(name = "telemetry.store.type", havingValue = "postgres", matchIfMissing = true)
public class PostgresEventStore implements EventStore {

    private static final TypeReference<Map<String, Object>> MAP_TYPE_REF = new TypeReference<>() {};
    private static final String BASE_SELECT = """
            SELECT event_id, event_type, source_service, severity, duration_ms,
                   metadata::text AS metadata_json, trace_id, recorded_at
            FROM telemetry_events
            """;

    private final NamedParameterJdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    private final RowMapper<TelemetryEvent> eventRowMapper = (rs, rowNum) -> TelemetryEvent.builder()
            .eventId(rs.getString("event_id"))
            .eventType(rs.getString("event_type"))
            .sourceService(rs.getString("source_service"))
            .severity(Severity.valueOf(rs.getString("severity")))
            .durationMs(rs.getObject("duration_ms", Long.class))
            .metadata(deserializeMetadata(rs.getString("metadata_json")))
            .traceId(rs.getString("trace_id"))
            .recordedAt(rs.getTimestamp("recorded_at").toInstant())
            .build();

    @Override
    public void record(TelemetryEvent event) {
        String sql = """
                INSERT INTO telemetry_events (
                    event_id, event_type, source_service, severity, duration_ms, metadata, trace_id, recorded_at
                ) VALUES (
                    :eventId, :eventType, :sourceService, :severity, :durationMs,
                    CAST(:metadata AS jsonb), :traceId, :recordedAt
                )
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("eventId", event.getEventId())
                .addValue("eventType", event.getEventType())
                .addValue("sourceService", event.getSourceService())
                .addValue("severity", event.getSeverity().name())
                .addValue("durationMs", event.getDurationMs())
                .addValue("metadata", serializeMetadata(event.getMetadata()))
                .addValue("traceId", event.getTraceId())
                .addValue("recordedAt", Timestamp.from(event.getRecordedAt()));

        jdbcTemplate.update(sql, params);
    }

    @Override
    public List<TelemetryEvent> getAllEvents() {
        return jdbcTemplate.query(BASE_SELECT + " ORDER BY recorded_at ASC", eventRowMapper);
    }

    @Override
    public List<TelemetryEvent> getEventsByType(String eventType) {
        String sql = BASE_SELECT + " WHERE event_type = :eventType ORDER BY recorded_at ASC";
        return jdbcTemplate.query(sql, Map.of("eventType", eventType), eventRowMapper);
    }

    @Override
    public List<TelemetryEvent> getEventsSince(Instant since, String eventType, Map<String, String> metadataFilter) {
        StringBuilder sql = new StringBuilder(BASE_SELECT);
        List<String> conditions = new ArrayList<>();
        MapSqlParameterSource params = new MapSqlParameterSource();

        if (since != null) {
            conditions.add("recorded_at >= :since");
            params.addValue("since", Timestamp.from(since));
        }
        if (eventType != null) {
            conditions.add("event_type = :eventType");
            params.addValue("eventType", eventType);
        }
        if (metadataFilter != null && !metadataFilter.isEmpty()) {
            conditions.add("metadata @> CAST(:metadataFilter AS jsonb)");
            params.addValue("metadataFilter", serializeJson(metadataFilter));
        }

        if (!conditions.isEmpty()) {
            sql.append(" WHERE ").append(String.join(" AND ", conditions));
        }
        sql.append(" ORDER BY recorded_at ASC");

        return jdbcTemplate.query(sql.toString(), params, eventRowMapper);
    }

    @Override
    public DashboardResponse getDashboardSummary(Instant since, String periodLabel, int page, int featurePage) {
        MapSqlParameterSource windowParams = new MapSqlParameterSource();
        String sinceClause = "";
        if (since != null) {
            sinceClause = "recorded_at >= :since";
            windowParams.addValue("since", Timestamp.from(since));
        }

        List<TopUserCount> topUsers = queryTopUsers(sinceClause, windowParams);
        ErrorPageResponse errorPage = queryErrorPage(sinceClause, windowParams, page);
        FeatureSummaryPageResponse featureSummaryPage = queryFeatureSummaryPage(sinceClause, windowParams, featurePage);

        return DashboardResponse.builder()
                .period(periodLabel)
                .since(since)
                .generatedAt(Instant.now())
                .topUsers(topUsers)
                .errors(errorPage)
                .features(featureSummaryPage)
                .build();
    }

    @Override
    public Optional<TelemetryEvent> findById(String eventId) {
        String sql = BASE_SELECT + " WHERE event_id = :eventId";
        List<TelemetryEvent> results = jdbcTemplate.query(sql, Map.of("eventId", eventId), eventRowMapper);
        return results.stream().findFirst();
    }

    @Override
    public long getTotalEvents() {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM telemetry_events",
                Collections.emptyMap(),
                Long.class);
        return count != null ? count : 0L;
    }

    @Override
    public Map<String, Map<Severity, Long>> getSummarySnapshot() {
        String sql = """
                SELECT event_type, severity, COUNT(*) AS event_count
                FROM telemetry_events
                GROUP BY event_type, severity
                ORDER BY event_type ASC
                """;
        Map<String, Map<Severity, Long>> snapshot = new LinkedHashMap<>();
        jdbcTemplate.query(sql, rs -> {
            String eventType = rs.getString("event_type");
            Severity severity = Severity.valueOf(rs.getString("severity"));
            long count = rs.getLong("event_count");
            snapshot.computeIfAbsent(eventType, key -> new EnumMap<>(Severity.class))
                    .put(severity, count);
        });

        Map<String, Map<Severity, Long>> immutableSnapshot = new LinkedHashMap<>();
        snapshot.forEach((eventType, severityMap) ->
                immutableSnapshot.put(eventType, Collections.unmodifiableMap(severityMap)));
        return Collections.unmodifiableMap(immutableSnapshot);
    }

    private List<TopUserCount> queryTopUsers(String sinceClause, MapSqlParameterSource windowParams) {
        MapSqlParameterSource params = new MapSqlParameterSource(windowParams.getValues())
                .addValue("anonymousUser", ANONYMOUS_USER)
                .addValue("limit", DASHBOARD_TOP_LIMIT);
        String where = sinceClause.isEmpty() ? "" : " WHERE " + sinceClause;
        String sql = """
                SELECT COALESCE(NULLIF(BTRIM(metadata->>'user'), ''), :anonymousUser) AS resolved_user,
                       COUNT(*) AS event_count
                FROM telemetry_events
                """ + where + """
                 GROUP BY resolved_user
                 ORDER BY event_count DESC, resolved_user ASC
                 LIMIT :limit
                """;
        return jdbcTemplate.query(sql, params, (rs, rowNum) -> TopUserCount.builder()
                .user(rs.getString("resolved_user"))
                .count(rs.getLong("event_count"))
                .build());
    }

    private ErrorPageResponse queryErrorPage(String sinceClause, MapSqlParameterSource windowParams, int page) {
        String where = sinceClause.isEmpty()
                ? " WHERE severity = 'ERROR'"
                : " WHERE severity = 'ERROR' AND " + sinceClause;
        Long totalCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM telemetry_events" + where,
                windowParams,
                Long.class);
        long totalElements = totalCount != null ? totalCount : 0L;
        int totalPages = (int) Math.ceil((double) totalElements / ERROR_PAGE_SIZE);
        int offset = page * ERROR_PAGE_SIZE;

        List<TelemetryEvent> content;
        if (totalElements == 0 || offset >= totalElements) {
            content = Collections.emptyList();
        } else {
            MapSqlParameterSource pageParams = new MapSqlParameterSource(windowParams.getValues())
                    .addValue("pageSize", ERROR_PAGE_SIZE)
                    .addValue("offset", offset);
            String sql = BASE_SELECT + where + " ORDER BY recorded_at DESC LIMIT :pageSize OFFSET :offset";
            content = jdbcTemplate.query(sql, pageParams, eventRowMapper);
        }

        return ErrorPageResponse.builder()
                .content(content)
                .page(page)
                .size(ERROR_PAGE_SIZE)
                .totalElements(totalElements)
                .totalPages(totalPages)
                .build();
    }

    private FeatureSummaryPageResponse queryFeatureSummaryPage(
            String sinceClause, MapSqlParameterSource windowParams, int featurePage) {
        String where = sinceClause.isEmpty() ? "" : " WHERE " + sinceClause;
        MapSqlParameterSource countParams = new MapSqlParameterSource(windowParams.getValues())
                .addValue("unspecifiedFeature", UNSPECIFIED_FEATURE);
        String countSql = """
                SELECT COUNT(DISTINCT COALESCE(NULLIF(BTRIM(metadata->>'feature'), ''), :unspecifiedFeature))
                FROM telemetry_events
                """ + where;
        Long totalCount = jdbcTemplate.queryForObject(countSql, countParams, Long.class);
        long totalElements = totalCount != null ? totalCount : 0L;
        int totalPages = (int) Math.ceil((double) totalElements / FEATURE_PAGE_SIZE);
        int offset = featurePage * FEATURE_PAGE_SIZE;

        List<FeatureExecutionSummary> content;
        if (totalElements == 0 || offset >= totalElements) {
            content = Collections.emptyList();
        } else {
            MapSqlParameterSource pageParams = new MapSqlParameterSource(windowParams.getValues())
                    .addValue("unspecifiedFeature", UNSPECIFIED_FEATURE)
                    .addValue("implementEventType", IMPLEMENT_EVENT_TYPE)
                    .addValue("statusCompleted", FEATURE_STATUS_COMPLETED)
                    .addValue("statusInProgress", FEATURE_STATUS_IN_PROGRESS)
                    .addValue("pageSize", FEATURE_PAGE_SIZE)
                    .addValue("offset", offset);
            String sql = """
                    WITH filtered AS (
                        SELECT COALESCE(NULLIF(BTRIM(metadata->>'feature'), ''), :unspecifiedFeature) AS feature_name,
                               NULLIF(BTRIM(metadata->>'user'), '') AS user_name,
                               NULLIF(BTRIM(metadata->>'agent'), '') AS agent_name,
                               event_type,
                               severity,
                               COALESCE(duration_ms, 0) AS duration_ms,
                               recorded_at
                        FROM telemetry_events
                    """ + where + """
                    ),
                    grouped AS (
                        SELECT feature_name,
                               COALESCE(ARRAY_AGG(DISTINCT user_name ORDER BY user_name) FILTER (WHERE user_name IS NOT NULL), ARRAY[]::text[]) AS users,
                               COALESCE(ARRAY_AGG(DISTINCT agent_name ORDER BY agent_name) FILTER (WHERE agent_name IS NOT NULL), ARRAY[]::text[]) AS agents,
                               SUM(duration_ms)::bigint AS total_duration_ms,
                               COUNT(*)::bigint AS command_count,
                               MAX(recorded_at) AS last_execution
                        FROM filtered
                        GROUP BY feature_name
                    ),
                    latest_status AS (
                        SELECT DISTINCT ON (feature_name)
                               feature_name,
                               CASE
                                   WHEN event_type = :implementEventType AND severity = 'INFO' THEN :statusCompleted
                                   ELSE :statusInProgress
                               END AS status
                        FROM filtered
                        ORDER BY feature_name,
                                 recorded_at DESC,
                                 (event_type = :implementEventType AND severity = 'INFO') DESC
                    )
                    SELECT g.feature_name,
                           g.users,
                           g.agents,
                           ls.status,
                           g.total_duration_ms,
                           g.command_count,
                           g.last_execution
                    FROM grouped g
                    JOIN latest_status ls ON ls.feature_name = g.feature_name
                    ORDER BY g.last_execution DESC, g.feature_name ASC
                    LIMIT :pageSize OFFSET :offset
                    """;
            content = jdbcTemplate.query(sql, pageParams, (rs, rowNum) -> FeatureExecutionSummary.builder()
                    .feature(rs.getString("feature_name"))
                    .users(extractStringList(rs, "users"))
                    .agents(extractStringList(rs, "agents"))
                    .status(rs.getString("status"))
                    .totalDurationMs(rs.getLong("total_duration_ms"))
                    .commandCount(rs.getLong("command_count"))
                    .lastExecution(rs.getTimestamp("last_execution").toInstant())
                    .build());
        }

        return FeatureSummaryPageResponse.builder()
                .content(content)
                .page(featurePage)
                .size(FEATURE_PAGE_SIZE)
                .totalElements(totalElements)
                .totalPages(totalPages)
                .build();
    }

    private List<String> extractStringList(ResultSet rs, String column) throws SQLException {
        Array sqlArray = rs.getArray(column);
        if (sqlArray == null) {
            return Collections.emptyList();
        }
        Object raw = sqlArray.getArray();
        if (raw instanceof String[] strings) {
            return strings.length == 0 ? Collections.emptyList() : List.of(strings);
        }
        return Collections.emptyList();
    }

    private String serializeMetadata(Map<String, Object> metadata) {
        if (metadata == null || metadata.isEmpty()) {
            return "{}";
        }
        return serializeJson(metadata);
    }

    private String serializeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Failed to serialize metadata to JSONB", ex);
        }
    }

    private Map<String, Object> deserializeMetadata(String json) {
        if (json == null || json.isBlank()) {
            return Collections.emptyMap();
        }
        try {
            Map<String, Object> parsed = objectMapper.readValue(json, MAP_TYPE_REF);
            return parsed == null || parsed.isEmpty()
                    ? Collections.emptyMap()
                    : Collections.unmodifiableMap(parsed);
        } catch (JsonProcessingException ex) {
            log.warn("Failed to deserialize metadata JSONB payload: {}", ex.getMessage());
            return Collections.emptyMap();
        }
    }
}
