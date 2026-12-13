(() => {
  const PERIOD_LABELS = {
    "1h": "1 hour",
    "1d": "1 day",
    "10d": "10 days",
    "30d": "30 days",
    all: "all time",
  };

  const THEME_STORAGE_KEY = "telemetry-theme";
  const THEME_ICONS = {
    dark: '<circle cx="12" cy="12" r="5"></circle><line x1="12" y1="1" x2="12" y2="3"></line><line x1="12" y1="21" x2="12" y2="23"></line><line x1="4.22" y1="4.22" x2="5.64" y2="5.64"></line><line x1="18.36" y1="18.36" x2="19.78" y2="19.78"></line><line x1="1" y1="12" x2="3" y2="12"></line><line x1="21" y1="12" x2="23" y2="12"></line><line x1="4.22" y1="19.78" x2="5.64" y2="18.36"></line><line x1="18.36" y1="5.64" x2="19.78" y2="4.22"></line>',
    light: '<path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z"></path>',
  };

  const state = {
    period: "1d",
    page: 0,
    featurePage: 0,
    loading: false,
    data: null,
  };

  const el = {
    statusBadge: document.getElementById("status-badge"),
    statusText: document.getElementById("status-text"),
    periodSelect: document.getElementById("period-select"),
    lastUpdated: document.getElementById("last-updated-value"),
    themeToggleBtn: document.getElementById("theme-toggle-btn"),
    themeToggleIcon: document.getElementById("theme-toggle-icon"),
    themeToggleLabel: document.getElementById("theme-toggle-label"),
    reloadBtn: document.getElementById("reload-btn"),
    reloadIcon: document.getElementById("reload-icon"),
    errorBanner: document.getElementById("error-banner"),
    errorBannerMsg: document.getElementById("error-banner-message"),
    retryBtn: document.getElementById("retry-btn"),
    dismissBannerBtn: document.getElementById("dismiss-banner-btn"),
    usersWindowBadge: document.getElementById("users-window-badge"),
    featuresTotalBadge: document.getElementById("features-total-badge"),
    featuresBody: document.getElementById("features-body"),
    featuresPaginationInfo: document.getElementById("features-pagination-info"),
    featuresPrevPageBtn: document.getElementById("features-prev-page-btn"),
    featuresNextPageBtn: document.getElementById("features-next-page-btn"),
    errorsTotalBadge: document.getElementById("errors-total-badge"),
    topUsersBody: document.getElementById("top-users-body"),
    errorsBody: document.getElementById("errors-body"),
    paginationInfo: document.getElementById("pagination-info"),
    prevPageBtn: document.getElementById("prev-page-btn"),
    nextPageBtn: document.getElementById("next-page-btn"),
    modal: document.getElementById("error-modal"),
    modalMeta: document.getElementById("modal-meta"),
    modalErrorText: document.getElementById("modal-error-text"),
    closeModalBtn: document.getElementById("close-modal-btn"),
  };

  function escapeHtml(value) {
    if (value === null || value === undefined) return "—";
    return String(value)
      .replaceAll("&", "&amp;")
      .replaceAll("<", "&lt;")
      .replaceAll(">", "&gt;")
      .replaceAll('"', "&quot;")
      .replaceAll("'", "&#39;");
  }

  function metaValue(event, key) {
    const val = event?.metadata?.[key];
    if (val === null || val === undefined || String(val).trim() === "") {
      return "—";
    }
    return String(val);
  }

  function formatDuration(ms) {
    if (ms === null || ms === undefined || Number.isNaN(Number(ms))) return "—";
    const num = Number(ms);
    if (num >= 1000) {
      return `${(num / 1000).toFixed(2)} s`;
    }
    return `${num.toLocaleString()} ms`;
  }

  function formatTimestamp(iso) {
    if (!iso) return "—";
    const date = new Date(iso);
    if (Number.isNaN(date.getTime())) return escapeHtml(iso);
    return date.toLocaleString(undefined, {
      month: "short",
      day: "2-digit",
      hour: "2-digit",
      minute: "2-digit",
      second: "2-digit",
    });
  }

  function setStatus(mode, label) {
    el.statusBadge.className = `status-badge status-${mode}`;
    el.statusText.textContent = label;
  }

  function setLoading(isLoading) {
    state.loading = isLoading;
    el.reloadBtn.disabled = isLoading;
    el.periodSelect.disabled = isLoading;
    el.reloadIcon.classList.toggle("spinning", isLoading);
    if (isLoading) {
      setStatus("loading", "Refreshing");
    }
  }

  function showErrorBanner(message) {
    el.errorBannerMsg.textContent = message;
    el.errorBanner.classList.remove("hidden");
  }

  function hideErrorBanner() {
    el.errorBanner.classList.add("hidden");
  }

  function formatEmptyState(nounPhrase) {
    if (state.period === "all") {
      return `No ${nounPhrase} recorded.`;
    }
    return `No ${nounPhrase} recorded in the last ${escapeHtml(PERIOD_LABELS[state.period] || state.period)}.`;
  }

  function renderTopUsers(topUsers) {
    el.usersWindowBadge.textContent = state.period;
    if (!topUsers || topUsers.length === 0) {
      el.topUsersBody.innerHTML = `<div class="empty-state">${formatEmptyState("user activity")}</div>`;
      return;
    }

    const maxCount = Math.max(...topUsers.map((u) => u.count), 1);
    const rows = topUsers
      .map((entry) => {
        const pct = Math.max(4, Math.round((entry.count / maxCount) * 100));
        return `
          <div class="user-row">
            <div class="user-row-meta">
              <span class="user-name" title="${escapeHtml(entry.user)}">${escapeHtml(entry.user)}</span>
              <span class="user-count mono">${entry.count.toLocaleString()}</span>
            </div>
            <div class="bar-track">
              <div class="bar-fill" style="width: ${pct}%"></div>
            </div>
          </div>
        `;
      })
      .join("");

    el.topUsersBody.innerHTML = `<div class="user-list">${rows}</div>`;
  }

  function openErrorModal(evt) {
    const fields = [
      ["Recorded At", evt.recordedAt],
      ["Event ID", evt.eventId],
      ["Event Type", evt.eventType],
      ["Source Service", evt.sourceService],
      ["User", metaValue(evt, "user")],
      ["Runtime", metaValue(evt, "runtime")],
      ["Feature", metaValue(evt, "feature")],
      ["Agent", metaValue(evt, "agent")],
      ["Repo", metaValue(evt, "repo")],
    ];
    el.modalMeta.innerHTML = fields
      .map(([label, val]) => `<div><dt>${escapeHtml(label)}</dt><dd>${escapeHtml(val)}</dd></div>`)
      .join("");
    el.modalErrorText.textContent = metaValue(evt, "error");
    el.modal.classList.remove("hidden");
  }

  function renderTagList(values) {
    if (!Array.isArray(values) || values.length === 0) {
      return "—";
    }
    const chips = values.map((v) => `<span class="tag-chip">${escapeHtml(v)}</span>`).join("");
    return `<div class="tag-list">${chips}</div>`;
  }

  function renderFeatures(featurePage) {
    const total = featurePage?.totalElements ?? 0;
    const totalPages = Math.max(featurePage?.totalPages ?? 0, 1);
    const currentPage = featurePage?.page ?? 0;
    const pageSize = featurePage?.size ?? 5;
    const items = featurePage?.content ?? [];

    el.featuresTotalBadge.textContent = `${total.toLocaleString()} ${total === 1 ? "feature" : "features"}`;
    el.featuresPaginationInfo.textContent = `Page ${currentPage + 1} of ${totalPages}`;
    el.featuresPrevPageBtn.disabled = currentPage <= 0 || state.loading;
    el.featuresNextPageBtn.disabled = currentPage + 1 >= totalPages || state.loading;

    if (items.length === 0) {
      el.featuresBody.innerHTML = `<div class="empty-state">${formatEmptyState("Spec Kit feature activity")}</div>`;
      return;
    }

    const rows = items
      .map((item, idx) => {
        const rowNum = currentPage * pageSize + idx + 1;
        const isCompleted = item.status === "Completed";
        const statusClass = isCompleted ? "badge-completed" : "badge-in-progress";
        const statusLabel = item.status || "In Progress";
        const count = typeof item.commandCount === "number" ? item.commandCount.toLocaleString() : "0";
        return `
          <tr>
            <td class="mono">${rowNum}</td>
            <td class="mono">${escapeHtml(item.feature)}</td>
            <td>${renderTagList(item.users)}</td>
            <td>${renderTagList(item.agents)}</td>
            <td><span class="${statusClass}">${escapeHtml(statusLabel)}</span></td>
            <td class="mono">${escapeHtml(formatDuration(item.totalDurationMs))}</td>
            <td class="mono">${escapeHtml(count)}</td>
            <td class="mono">${escapeHtml(formatTimestamp(item.lastExecution))}</td>
          </tr>
        `;
      })
      .join("");

    el.featuresBody.innerHTML = `
      <table>
        <thead>
          <tr>
            <th>#</th>
            <th>Feature</th>
            <th>Users</th>
            <th>Agents</th>
            <th>Status</th>
            <th>Execution Time</th>
            <th>Commands Executed</th>
            <th>Last Execution</th>
          </tr>
        </thead>
        <tbody>${rows}</tbody>
      </table>
    `;
  }

  function renderErrorLog(errorPage) {
    const total = errorPage?.totalElements ?? 0;
    const totalPages = Math.max(errorPage?.totalPages ?? 0, 1);
    const currentPage = errorPage?.page ?? 0;
    const items = errorPage?.content ?? [];

    el.errorsTotalBadge.textContent = `${total.toLocaleString()} ${total === 1 ? "error" : "errors"}`;
    el.paginationInfo.textContent = `Page ${currentPage + 1} of ${totalPages}`;
    el.prevPageBtn.disabled = currentPage <= 0 || state.loading;
    el.nextPageBtn.disabled = currentPage + 1 >= totalPages || state.loading;

    if (items.length === 0) {
      el.errorsBody.innerHTML = `<div class="empty-state">${formatEmptyState("errors")}</div>`;
      return;
    }

    const rows = items
      .map((evt, idx) => {
        const errText = metaValue(evt, "error");
        return `
          <tr>
            <td class="mono">${escapeHtml(formatTimestamp(evt.recordedAt))}</td>
            <td class="mono cell-id" title="${escapeHtml(evt.eventId)}">${escapeHtml(evt.eventId)}</td>
            <td class="mono">${escapeHtml(evt.eventType)}</td>
            <td>${escapeHtml(evt.sourceService)}</td>
            <td>${escapeHtml(metaValue(evt, "user"))}</td>
            <td class="mono">${escapeHtml(metaValue(evt, "runtime"))}</td>
            <td>${escapeHtml(metaValue(evt, "feature"))}</td>
            <td>${escapeHtml(metaValue(evt, "agent"))}</td>
            <td>${escapeHtml(metaValue(evt, "repo"))}</td>
            <td>
              <button type="button" class="cell-error-btn" data-error-idx="${idx}" title="Click to inspect full error">
                ${escapeHtml(errText)}
              </button>
            </td>
          </tr>
        `;
      })
      .join("");

    el.errorsBody.innerHTML = `
      <table>
        <thead>
          <tr>
            <th>Recorded At</th>
            <th>Event ID</th>
            <th>Event Type</th>
            <th>Source</th>
            <th>User</th>
            <th>Runtime</th>
            <th>Feature</th>
            <th>Agent</th>
            <th>Repo</th>
            <th>Error</th>
          </tr>
        </thead>
        <tbody>${rows}</tbody>
      </table>
    `;

    el.errorsBody.querySelectorAll(".cell-error-btn").forEach((btn) => {
      btn.addEventListener("click", () => {
        const idx = Number(btn.getAttribute("data-error-idx"));
        if (items[idx]) {
          openErrorModal(items[idx]);
        }
      });
    });
  }

  async function loadDashboard() {
    setLoading(true);
    try {
      const url = `/api/v1/events?view=dashboard&period=${encodeURIComponent(state.period)}&page=${state.page}&featurePage=${state.featurePage}`;
      const response = await fetch(url, { headers: { Accept: "application/json" } });
      if (!response.ok) {
        let message = `HTTP ${response.status}`;
        try {
          const errBody = await response.json();
          if (errBody?.errorMessage) {
            message = `${errBody.errorCode || "ERROR"}: ${errBody.errorMessage}`;
          }
        } catch {
          // Ignore non-JSON error body
        }
        throw new Error(message);
      }

      const payload = await response.json();
      state.data = payload;
      hideErrorBanner();
      setStatus("connected", "Connected");
      el.lastUpdated.textContent = formatTimestamp(payload.generatedAt || new Date().toISOString());

      renderTopUsers(payload.topUsers);
      renderFeatures(payload.features);
      renderErrorLog(payload.errors);
    } catch (err) {
      setStatus("disconnected", "Disconnected");
      showErrorBanner(err.message || "Failed to fetch dashboard telemetry");
    } finally {
      setLoading(false);
      if (state.data) {
        const errorTotalPages = Math.max(state.data.errors?.totalPages ?? 0, 1);
        el.prevPageBtn.disabled = state.page <= 0;
        el.nextPageBtn.disabled = state.page + 1 >= errorTotalPages;

        const featureTotalPages = Math.max(state.data.features?.totalPages ?? 0, 1);
        el.featuresPrevPageBtn.disabled = state.featurePage <= 0;
        el.featuresNextPageBtn.disabled = state.featurePage + 1 >= featureTotalPages;
      }
    }
  }

  el.periodSelect.addEventListener("change", () => {
    state.period = el.periodSelect.value;
    state.page = 0;
    state.featurePage = 0;
    loadDashboard();
  });

  el.reloadBtn.addEventListener("click", loadDashboard);
  el.retryBtn.addEventListener("click", loadDashboard);
  el.dismissBannerBtn.addEventListener("click", hideErrorBanner);

  el.featuresPrevPageBtn.addEventListener("click", () => {
    if (state.featurePage > 0) {
      state.featurePage -= 1;
      loadDashboard();
    }
  });

  el.featuresNextPageBtn.addEventListener("click", () => {
    state.featurePage += 1;
    loadDashboard();
  });

  el.prevPageBtn.addEventListener("click", () => {
    if (state.page > 0) {
      state.page -= 1;
      loadDashboard();
    }
  });

  el.nextPageBtn.addEventListener("click", () => {
    state.page += 1;
    loadDashboard();
  });

  el.closeModalBtn.addEventListener("click", () => el.modal.classList.add("hidden"));
  el.modal.addEventListener("click", (event) => {
    if (event.target === el.modal) {
      el.modal.classList.add("hidden");
    }
  });

  function getActiveTheme() {
    return document.documentElement.dataset.theme === "dark" ? "dark" : "light";
  }

  function applyTheme(theme) {
    const resolved = theme === "dark" ? "dark" : "light";
    const isDark = resolved === "dark";
    document.documentElement.dataset.theme = resolved;
    if (el.themeToggleBtn) {
      el.themeToggleBtn.setAttribute("aria-pressed", String(isDark));
      el.themeToggleBtn.setAttribute(
        "aria-label",
        isDark ? "Switch to light mode" : "Switch to dark mode"
      );
    }
    if (el.themeToggleIcon) {
      el.themeToggleIcon.innerHTML = isDark ? THEME_ICONS.dark : THEME_ICONS.light;
    }
    if (el.themeToggleLabel) {
      el.themeToggleLabel.textContent = isDark ? "Light" : "Dark";
    }
  }

  function persistTheme(theme) {
    try {
      localStorage.setItem(THEME_STORAGE_KEY, theme);
    } catch {
      // Ignore storage errors in restricted/private browser contexts
    }
  }

  el.themeToggleBtn?.addEventListener("click", () => {
    const nextTheme = getActiveTheme() === "dark" ? "light" : "dark";
    applyTheme(nextTheme);
    persistTheme(nextTheme);
  });

  applyTheme(getActiveTheme());
  loadDashboard();
})();
