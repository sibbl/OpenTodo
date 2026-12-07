package app.opentodo

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Configuration of the pinned interactive view notification (android-pinned-view-notification D3).
 * Stored on the device only; never synced. Pure Kotlin for JVM tests.
 */
data class PinnedViewConfig(
    val enabled: Boolean = false,
    val view: Kind = Kind.TODAY,
    val projectId: String? = null,
    val viewId: String? = null,
    val viewName: String? = null,
) {
    enum class Kind(val wire: String) {
        TODAY("today"),
        UPCOMING("upcoming"),
        INBOX("inbox"),
        PROJECT("project"),
        VIEW("view"),
        ;

        companion object {
            fun fromWire(s: String?): Kind = entries.firstOrNull { it.wire == s } ?: TODAY
        }
    }

    /** Stable identity key matching the current view in the in-app menu (`kind:id`). */
    fun targetKey(): String = when (view) {
        Kind.PROJECT -> "project:${projectId ?: ""}"
        Kind.VIEW -> "view:${viewId ?: ""}"
        else -> "${view.wire}:"
    }

    fun toJson(): String = JSONObject().apply {
        put("enabled", enabled)
        put("view", view.wire)
        if (!projectId.isNullOrEmpty()) put("projectId", projectId)
        if (!viewId.isNullOrEmpty()) put("viewId", viewId)
        if (!viewName.isNullOrEmpty()) put("viewName", viewName)
    }.toString()

    /** The web app route opened by tapping the notification header or "+ N more". */
    fun openPath(): String = when (view) {
        Kind.TODAY -> "/today"
        Kind.UPCOMING -> "/upcoming"
        Kind.INBOX -> "/inbox"
        Kind.PROJECT -> projectId?.takeIf { it.isNotEmpty() }?.let { WidgetAction.projectPath(it) } ?: "/projects"
        Kind.VIEW -> viewId?.takeIf { it.isNotEmpty() }?.let { "/views/" + URLEncoder.encode(it, "UTF-8") } ?: "/views"
    }

    companion object {
        fun parse(json: String?): PinnedViewConfig {
            if (json.isNullOrEmpty()) return PinnedViewConfig()
            val o = try { JSONObject(json) } catch (e: Exception) { return PinnedViewConfig() }
            val kind = Kind.fromWire(o.optString("view"))
            val proj = if (o.isNull("projectId")) null else o.optString("projectId").take(200).ifEmpty { null }
            val vid = if (o.isNull("viewId")) null else o.optString("viewId").take(200).ifEmpty { null }
            val vname = if (o.isNull("viewName")) null else o.optString("viewName").take(120).ifEmpty { null }
            return PinnedViewConfig(
                enabled = o.optBoolean("enabled", false),
                view = kind,
                projectId = if (kind == Kind.PROJECT) proj else null,
                viewId = if (kind == Kind.VIEW) vid else null,
                viewName = if (kind == Kind.VIEW) vname else null,
            )
        }
    }
}

/** Device-local snapshot of a saved Custom View published from the WebView. */
data class SavedViewSnapshot(
    val id: String,
    val name: String,
    val count: Int,
    val rows: List<WidgetModel.Row>,
)

/** Parses and merges custom saved view snapshots stored in [Prefs.savedViews]. Pure for tests. */
object SavedViewsCache {
    fun parse(json: String?): List<SavedViewSnapshot> {
        if (json.isNullOrBlank()) return emptyList()
        val arr = try { JSONArray(json) } catch (e: Exception) { return emptyList() }
        val out = ArrayList<SavedViewSnapshot>(arr.length().coerceAtMost(40))
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id").take(200).ifEmpty { continue }
            val name = o.optString("name").take(120).ifEmpty { continue }
            val rawRows = o.optJSONArray("rows")
            val rows = ArrayList<WidgetModel.Row>()
            if (rawRows != null) {
                for (j in 0 until rawRows.length()) {
                    val r = rawRows.optJSONObject(j) ?: continue
                    val rid = r.optString("id").take(200).ifEmpty { continue }
                    rows += WidgetModel.Row(
                        id = rid,
                        title = if (r.isNull("title")) null else r.optString("title").take(200).ifEmpty { null },
                        time = if (r.isNull("time")) null else r.optString("time").take(20).ifEmpty { null },
                        date = if (r.isNull("date")) null else r.optString("date").take(10).ifEmpty { null },
                        project = if (r.isNull("project")) null else r.optString("project").take(80).ifEmpty { null },
                        priority = r.optInt("priority", 0).coerceIn(0, 4),
                        overdue = r.optBoolean("overdue", false),
                    )
                    if (rows.size >= 30) break
                }
            }
            val count = o.optInt("count", rows.size).coerceAtLeast(rows.size)
            out += SavedViewSnapshot(id = id, name = name, count = count, rows = rows)
            if (out.size >= 40) break
        }
        return out
    }

    /** Merges newly published views with existing ones, preserving richer row lists for views not currently open. */
    fun merge(existingJson: String?, incomingJson: String?): String {
        val prev = parse(existingJson).associateBy { it.id }
        val next = parse(incomingJson)
        if (next.isEmpty()) return existingJson ?: "[]"
        val merged = JSONArray()
        for (v in next) {
            val chosen = v
            merged.put(
                JSONObject().apply {
                    put("id", chosen.id)
                    put("name", chosen.name)
                    put("count", chosen.count)
                    put(
                        "rows",
                        JSONArray().apply {
                            for (r in chosen.rows) {
                                put(
                                    JSONObject().apply {
                                        put("id", r.id)
                                        if (r.title != null) put("title", r.title)
                                        if (r.time != null) put("time", r.time)
                                        if (r.date != null) put("date", r.date)
                                        if (r.project != null) put("project", r.project)
                                        put("priority", r.priority)
                                        put("overdue", r.overdue)
                                    },
                                )
                            }
                        },
                    )
                },
            )
        }
        return merged.toString()
    }
}

/** Resolved rows, count, and completion metadata for a [PinnedViewConfig] from [WidgetModel]. Pure for tests. */
data class PinnedViewSlice(
    val count: Int,
    val rows: List<WidgetModel.Row>,
    val more: Int,
    val upcomingDates: Boolean,
    val projectName: String? = null,
    val missingProject: Boolean = false,
) {
    companion object {
        const val MAX_ROWS = 5

        fun resolve(
            config: PinnedViewConfig,
            model: WidgetModel,
            pending: Set<String>,
            savedViews: List<SavedViewSnapshot> = emptyList(),
        ): PinnedViewSlice = when (config.view) {
            PinnedViewConfig.Kind.TODAY -> {
                val visible = if (model.locked) emptyList() else model.visibleRows(pending)
                val count = model.visibleCount(pending)
                val shown = visible.take(MAX_ROWS)
                PinnedViewSlice(count, shown, (count - shown.size).coerceAtLeast(0), upcomingDates = false)
            }
            PinnedViewConfig.Kind.UPCOMING -> {
                val visible = if (model.locked) emptyList() else model.upcomingItems(pending).filterIsInstance<WidgetModel.Item.Task>().map { it.row }
                val count = model.upcomingCount(pending)
                val shown = visible.take(MAX_ROWS)
                PinnedViewSlice(count, shown, (count - shown.size).coerceAtLeast(0), upcomingDates = true)
            }
            PinnedViewConfig.Kind.INBOX -> {
                val visible = if (model.locked) emptyList() else model.inboxItems(pending).filterIsInstance<WidgetModel.Item.Task>().map { it.row }
                val count = model.inboxCount(pending)
                val shown = visible.take(MAX_ROWS)
                PinnedViewSlice(count, shown, (count - shown.size).coerceAtLeast(0), upcomingDates = false)
            }
            PinnedViewConfig.Kind.PROJECT -> {
                val project = model.project(config.projectId)
                if (project == null) {
                    PinnedViewSlice(0, emptyList(), 0, upcomingDates = false, missingProject = true)
                } else {
                    val visible = if (model.locked) emptyList() else model.projectItems(project, pending).filterIsInstance<WidgetModel.Item.Task>().map { it.row }
                    val count = model.projectCount(project, pending)
                    val shown = visible.take(MAX_ROWS)
                    PinnedViewSlice(count, shown, (count - shown.size).coerceAtLeast(0), upcomingDates = false, projectName = project.name)
                }
            }
            PinnedViewConfig.Kind.VIEW -> {
                val sv = savedViews.firstOrNull { it.id == config.viewId }
                if (sv == null) {
                    PinnedViewSlice(0, emptyList(), 0, upcomingDates = false, projectName = config.viewName, missingProject = config.viewId.isNullOrEmpty())
                } else {
                    val visible = if (model.locked) emptyList() else sv.rows.filterNot { it.id in pending }
                    val hidden = if (model.locked) 0 else sv.rows.count { it.id in pending }
                    val count = (sv.count - hidden).coerceAtLeast(0)
                    val shown = visible.take(MAX_ROWS)
                    PinnedViewSlice(count, shown, (count - shown.size).coerceAtLeast(0), upcomingDates = true, projectName = sv.name)
                }
            }
        }
    }
}

/**
 * Ongoing, silent pinned view notification (android-pinned-view-notification): compact collapsed
 * summary with top task + Quick add, expanding into up to 5 interactive tasks with one-tap
 * completion circles, task links, Quick add, and a Configure button.
 */
object PinnedNotification {
    const val CHANNEL = "pinned-view"
    const val ID = 7310
    const val ACTION_COMPLETE = "app.opentodo.PINNED_COMPLETE"
    const val EXTRA_TASK_ID = "taskId"
    const val EXTRA_DATE = "date"
    private const val CODE_OPEN = 7311
    private const val CODE_ADD = 7312
    private const val CODE_CONFIG = 7313
    private const val CODE_ROW_OPEN_BASE = 7320
    private const val CODE_ROW_COMPLETE_BASE = 7340

    fun config(context: Context): PinnedViewConfig = PinnedViewConfig.parse(Prefs(context).pinnedView)

    fun saveAndRefresh(context: Context, config: PinnedViewConfig) {
        Prefs(context).pinnedView = if (config.enabled) config.toJson() else null
        if (config.enabled) show(context) else cancel(context)
    }

    fun restore(context: Context) {
        if (config(context).enabled) show(context)
    }

    fun refreshIfActive(context: Context) {
        if (config(context).enabled) show(context)
    }

    fun cancel(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID)
    }

    /** Human-readable status for the in-app Settings card (e.g. "Today", "Home", or off). */
    fun statusSummary(context: Context): String {
        val cfg = config(context)
        if (!cfg.enabled) return context.getString(R.string.pinned_view_enable)
        val model = WidgetModel.parse(Prefs(context).widget)
        return when (cfg.view) {
            PinnedViewConfig.Kind.TODAY -> context.getString(R.string.widget_today)
            PinnedViewConfig.Kind.UPCOMING -> context.getString(R.string.widget_upcoming)
            PinnedViewConfig.Kind.INBOX -> context.getString(R.string.widget_inbox)
            PinnedViewConfig.Kind.PROJECT -> model?.project(cfg.projectId)?.name ?: context.getString(R.string.widget_project)
            PinnedViewConfig.Kind.VIEW -> {
                val sv = SavedViewsCache.parse(Prefs(context).savedViews).firstOrNull { it.id == cfg.viewId }
                sv?.name ?: cfg.viewName ?: context.getString(R.string.pinned_view_title)
            }
        }
    }

    /** Active target key (`kind:id`) or empty string when disabled, used to label the view menu toggle. */
    fun activeKey(context: Context): String {
        val cfg = config(context)
        return if (cfg.enabled) cfg.targetKey() else ""
    }

    /**
     * Document-start script for the visible app (`MainActivity`):
     * 1) Renders a native-styled Settings section inside Settings → Notifications and Quick add.
     * 2) Adds a "Pin as notification" / "Unpin notification" item to every view page's `...` menu
     *    (Today, Upcoming, Inbox, Projects, and Custom Saved Views).
     * 3) Publishes saved Custom Views + live task rows from IndexedDB/DOM via `publishSavedViews`.
     */
    fun settingsScript(
        title: String,
        buttonLabel: String,
        status: String,
        pinLabel: String,
        unpinLabel: String,
        activeKey: String,
    ): String {
        val qTitle = JSONObject.quote(title)
        val qBtn = JSONObject.quote(buttonLabel)
        val qStatus = JSONObject.quote(status)
        val qPin = JSONObject.quote(pinLabel)
        val qUnpin = JSONObject.quote(unpinLabel)
        val qKey = JSONObject.quote(activeKey)
        return """
            (function () {
              if (window.__opentodoPinnedSettings) return;
              window.__opentodoPinnedSettings = true;
              var curStatus = $qStatus;
              var curKey = $qKey;
              var lastTrigger = null;
              document.addEventListener('pointerdown', function (e) {
                if (e && e.target && e.target.closest) lastTrigger = e.target.closest('button, [role="button"]');
              }, true);
              window.__opentodoPinnedUpdate = function (s, key) {
                curStatus = String(s || '');
                if (typeof key === 'string') curKey = key;
                document.querySelectorAll('[data-opentodo-pinned-status]').forEach(function (el) { el.textContent = curStatus; });
              };
              function currentRoute() {
                var p = (location.pathname || '').replace(/\/+$/, '') || '/';
                if (p === '/' || p === '/inbox') return { kind: 'inbox', id: '', name: '', help: 'inbox' };
                if (p === '/today' || p === '/loop' || p === '/daily') return { kind: 'today', id: '', name: '', help: 'today' };
                if (p === '/upcoming') return { kind: 'upcoming', id: '', name: '', help: 'upcoming' };
                var mp = p.match(/^\/projects?\/([^\/]+)$/);
                if (mp && mp[1] !== 'new') return { kind: 'project', id: decodeURIComponent(mp[1]), name: headingText(), help: 'project' };
                var mv = p.match(/^\/views?\/([^\/]+)$/);
                if (mv && mv[1] !== 'new') return { kind: 'view', id: decodeURIComponent(mv[1]), name: headingText(), help: 'saved-filter' };
                return null;
              }
              function headingText() {
                var h = document.querySelector('main h1, h1');
                if (!h) return '';
                var txt = (h.textContent || '').trim();
                var parts = txt.split(/[›»\/]/);
                return (parts[parts.length - 1] || txt).trim();
              }
              function isPageMenu(menu, route) {
                if (!menu || !route) return false;
                if (menu.querySelector('[data-submenu-back]')) return false;
                if (menu.querySelector('[role="menuitem"][data-help-screen="' + route.help + '"]')) return true;
                if (lastTrigger && !lastTrigger.closest('[role="alertdialog"], [role="dialog"], [data-task-id], aside, nav')) {
                  var pageActions = lastTrigger.closest('header[data-page-header] [data-page-actions]');
                  if (pageActions && pageActions.querySelector('button[data-help-screen="' + route.help + '"]:not([role="menuitem"])')) {
                    var triggers = pageActions.querySelectorAll('button[aria-haspopup="menu"]');
                    if (triggers.length > 0 && triggers[triggers.length - 1] === lastTrigger) return true;
                  }
                }
                return false;
              }
              function mountMenuPin() {
                var route = currentRoute();
                var menus = document.querySelectorAll('[role="menu"]');
                for (var i = 0; i < menus.length; i++) {
                  var menu = menus[i];
                  var existing = menu.querySelector('[data-opentodo-pin-item]');
                  var ok = isPageMenu(menu, route);
                  if (!ok) {
                    if (existing) existing.remove();
                    continue;
                  }
                  if (existing) continue;
                  var helpItem = menu.querySelector('[role="menuitem"][data-help-screen="' + route.help + '"]');
                  var sample = helpItem || menu.querySelector('[role="menuitem"]:not([data-danger])') || menu.querySelector('[role="menuitem"]');
                  if (!sample || !sample.parentElement) continue;
                  var targetKey = route.kind + ':' + (route.id || '');
                  var isPinned = curKey === targetKey;
                  var btn = document.createElement('button');
                  btn.type = 'button';
                  btn.setAttribute('role', 'menuitem');
                  btn.setAttribute('data-opentodo-pin-item', '1');
                  btn.className = sample.className;
                  var bellSvg = isPinned
                    ? '<svg xmlns="http://www.w3.org/2000/svg" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" class="shrink-0" aria-hidden="true"><path d="M8.7 3A6 6 0 0 1 18 8a21.3 21.3 0 0 0 .6 5"/><path d="M17 17H3s3-2 3-9a4.67 4.67 0 0 1 .3-1.7"/><path d="M10.3 21a1.94 1.94 0 0 0 3.4 0"/><path d="m2 2 20 20"/></svg>'
                    : '<svg xmlns="http://www.w3.org/2000/svg" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round" class="shrink-0" aria-hidden="true"><path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9"/><path d="M10.3 21a1.94 1.94 0 0 0 3.4 0"/></svg>';
                  btn.innerHTML = bellSvg + '<span></span>';
                  btn.lastChild.textContent = isPinned ? $qUnpin : $qPin;
                  btn.addEventListener('click', (function (r) {
                    return function (ev) {
                      ev.preventDefault();
                      ev.stopPropagation();
                      function sendPin() {
                        try {
                          window.opentodoNative && window.opentodoNative.postMessage(JSON.stringify({
                            method: 'pinView',
                            args: [r.kind, r.id || '', r.name || '']
                          }));
                        } catch (e) {}
                      }
                      if (r.kind === 'view') {
                        syncSavedViews(true, sendPin);
                      } else {
                        sendPin();
                      }
                      document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
                    };
                  })(route));
                  if (helpItem && helpItem.parentElement) {
                    helpItem.parentElement.insertBefore(btn, helpItem);
                  } else {
                    (menu.querySelector('[role="none"]') || sample.parentElement).appendChild(btn);
                  }
                }
              }
              function shouldShowSettings() {
                var p = location.pathname || '';
                if (p.indexOf('/settings/notifications') === 0 || p.indexOf('/settings/capture/quick-add') === 0) return true;
                return !!document.querySelector('[data-testid="quick-add-notification"], [data-testid="location-reminders-settings"]');
              }
              function mountSettings() {
                if (!shouldShowSettings()) return;
                if (document.querySelector('[data-opentodo-pinned-settings]')) return;
                var anchor = document.querySelector('[data-testid="quick-add-notification"]') ||
                  document.querySelector('[data-testid="location-reminders-settings"]') ||
                  document.querySelector('[data-settings-card]');
                if (!anchor || !anchor.parentElement) return;
                var sec = document.createElement('section');
                sec.setAttribute('data-opentodo-pinned-settings', '1');
                sec.setAttribute('data-settings-card', '');
                sec.className = 'ui-settings-section';
                sec.style.marginTop = '1.5rem';
                var head = document.createElement('div');
                head.className = 'min-w-0';
                var h = document.createElement('h2');
                h.className = 'text-body font-semibold text-strong outline-none';
                h.textContent = $qTitle;
                head.appendChild(h);
                var body = document.createElement('div');
                body.className = 'mt-3 divide-y divide-soft border-y border-soft';
                var row = document.createElement('div');
                row.className = 'flex items-center justify-between gap-4 py-3';
                var left = document.createElement('div');
                left.className = 'min-w-0 flex-1';
                var lbl = document.createElement('div');
                lbl.className = 'text-body text-strong';
                lbl.textContent = $qTitle;
                var sub = document.createElement('div');
                sub.className = 'text-meta text-muted';
                sub.setAttribute('data-opentodo-pinned-status', '1');
                sub.textContent = curStatus;
                left.appendChild(lbl);
                left.appendChild(sub);
                var btn = document.createElement('button');
                btn.type = 'button';
                btn.className = 'ui-btn ui-btn--secondary ui-btn--sm shrink-0';
                btn.textContent = $qBtn;
                btn.addEventListener('click', function () {
                  try { window.opentodoNative && window.opentodoNative.postMessage(JSON.stringify({ method: 'openPinnedView', args: [] })); } catch (e) {}
                });
                row.appendChild(left);
                row.appendChild(btn);
                body.appendChild(row);
                sec.appendChild(head);
                sec.appendChild(body);
                anchor.parentElement.insertBefore(sec, anchor.nextSibling);
              }
              var syncTimer = null;
              var lastViewsHash = '';
              function evalBasicQuery(q, t, today, tomorrow, projById, labelById) {
                var s = String(q || '').trim().toLowerCase();
                if (!s) return false;
                var due = t.due && t.due.date ? String(t.due.date) : (typeof t.due === 'string' ? t.due.slice(0, 10) : '');
                var parts = s.split(/\s*\|\s*/);
                for (var oi = 0; oi < parts.length; oi++) {
                  var ands = parts[oi].split(/\s*&\s*/);
                  var ok = true;
                  for (var ai = 0; ai < ands.length; ai++) {
                    var tok = ands[ai].trim();
                    if (!tok) continue;
                    var neg = false;
                    if (tok[0] === '!') { neg = true; tok = tok.slice(1).trim(); }
                    var m = false;
                    if (tok === 'today') m = !!due && due <= today;
                    else if (tok === 'overdue') m = !!due && due < today;
                    else if (tok === 'tomorrow') m = due === tomorrow;
                    else if (tok === 'no date' || tok === 'nodate') m = !due;
                    else if (/^p[1-4]$/.test(tok)) m = Number(t.priority || 4) === Number(tok[1]);
                    else if (tok[0] === '@') {
                      var wantL = tok.slice(1);
                      var tids = Array.isArray(t.labels) ? t.labels : [];
                      for (var li = 0; li < tids.length; li++) {
                        var ln = labelById[tids[li]];
                        if (ln && ln.toLowerCase() === wantL) { m = true; break; }
                      }
                    } else if (tok[0] === '#') {
                      var wantP = tok.slice(1);
                      var pn = t.project_id && projById[t.project_id];
                      if (pn && pn.toLowerCase() === wantP) m = true;
                    } else {
                      m = String(t.title || '').toLowerCase().indexOf(tok) >= 0;
                    }
                    if (neg) m = !m;
                    if (!m) { ok = false; break; }
                  }
                  if (ok) return true;
                }
                return false;
              }
              function syncSavedViews(force, onDone) {
                var doneCalled = false;
                function finish() {
                  if (doneCalled) return;
                  doneCalled = true;
                  if (typeof onDone === 'function') { try { onDone(); } catch (e) {} }
                }
                if (!window.opentodoNative || !window.indexedDB) { finish(); return; }
                var req;
                try { req = indexedDB.open('opentodo'); } catch (e) { finish(); return; }
                req.onerror = finish;
                req.onsuccess = function () {
                  var db = req.result;
                  try {
                    if (!db.objectStoreNames.contains('views')) { db.close(); finish(); return; }
                    var stores = ['views'];
                    if (db.objectStoreNames.contains('tasks')) stores.push('tasks');
                    if (db.objectStoreNames.contains('projects')) stores.push('projects');
                    if (db.objectStoreNames.contains('labels')) stores.push('labels');
                    var tx = db.transaction(stores, 'readonly');
                    var reqs = {};
                    for (var i = 0; i < stores.length; i++) reqs[stores[i]] = tx.objectStore(stores[i]).getAll();
                    tx.oncomplete = function () {
                      try {
                        var views = (reqs.views && reqs.views.result || []).filter(function (v) { return v && v.id && !v.deleted_at && v.kind !== 'dashboard'; });
                        views.sort(function (a, b) { return (a.position || 0) - (b.position || 0); });
                        var tasks = (reqs.tasks && reqs.tasks.result || []).filter(function (t) { return t && t.id && !t.deleted_at && !t.completed_at; });
                        var taskById = {};
                        for (var i = 0; i < tasks.length; i++) taskById[tasks[i].id] = tasks[i];
                        var projById = {};
                        (reqs.projects && reqs.projects.result || []).forEach(function (p) { if (p && p.id && !p.deleted_at) projById[p.id] = p.name || ''; });
                        var labelById = {};
                        (reqs.labels && reqs.labels.result || []).forEach(function (l) { if (l && l.id && !l.deleted_at) labelById[l.id] = l.name || ''; });
                        var now = new Date();
                        var today = now.toISOString().slice(0, 10);
                        var tomorrow = new Date(now.getTime() + 86400000).toISOString().slice(0, 10);
                        var route = currentRoute();
                        var domIds = null;
                        if (route && route.kind === 'view') {
                          domIds = [];
                          document.querySelectorAll('[data-task-id]').forEach(function (el) {
                            var tid = el.getAttribute('data-task-id');
                            if (tid && domIds.indexOf(tid) < 0) domIds.push(tid);
                          });
                        }
                        function toRow(t) {
                          var due = t.due && t.due.date ? String(t.due.date) : (typeof t.due === 'string' ? t.due.slice(0, 10) : null);
                          var time = t.due && t.due.time ? String(t.due.time) : null;
                          return {
                            id: t.id,
                            title: String(t.title || ''),
                            overdue: !!(due && due < today),
                            priority: Number(t.priority || 4),
                            date: due,
                            time: time,
                            project: t.project_id ? (projById[t.project_id] || null) : null
                          };
                        }
                        var out = [];
                        for (var vi = 0; vi < views.length && out.length < 30; vi++) {
                          var v = views[vi];
                          var matched = [];
                          if (route && route.kind === 'view' && route.id === v.id && domIds) {
                            for (var di = 0; di < domIds.length; di++) {
                              var dt = taskById[domIds[di]];
                              if (dt) matched.push(dt);
                            }
                          } else {
                            for (var ti = 0; ti < tasks.length; ti++) {
                              if (evalBasicQuery(v.query, tasks[ti], today, tomorrow, projById, labelById)) matched.push(tasks[ti]);
                            }
                          }
                          out.push({
                            id: v.id,
                            name: String(v.name || ''),
                            count: matched.length,
                            rows: matched.slice(0, 25).map(toRow)
                          });
                        }
                        var payload = JSON.stringify(out);
                        if (force || payload !== lastViewsHash) {
                          lastViewsHash = payload;
                          window.opentodoNative.postMessage(JSON.stringify({ method: 'publishSavedViews', args: [payload] }));
                        }
                      } catch (e) {} finally { db.close(); finish(); }
                    };
                    tx.onerror = function () { db.close(); finish(); };
                  } catch (e) { try { db.close(); } catch (e2) {} finish(); }
                };
              }
              var quickTimer = null;
              function scheduleSync(fast) {
                if (syncTimer) clearTimeout(syncTimer);
                syncTimer = setTimeout(function () { syncSavedViews(false); }, fast ? 250 : 600);
                if (fast) {
                  if (quickTimer) clearTimeout(quickTimer);
                  quickTimer = setTimeout(function () { syncSavedViews(true); }, 950);
                }
              }
              function tick() {
                mountSettings();
                mountMenuPin();
                scheduleSync(false);
              }
              function start() {
                tick();
                new MutationObserver(tick).observe(document.documentElement, { childList: true, subtree: true });
                document.addEventListener('click', function () { scheduleSync(true); }, true);
                document.addEventListener('change', function () { scheduleSync(true); }, true);
              }
              if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start, { once: true });
              else start();
            })();
        """.trimIndent()
    }

    private fun channel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.channel_pinned_view), NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            },
        )
    }

    fun show(context: Context): Boolean {
        val cfg = config(context)
        if (!cfg.enabled) {
            cancel(context)
            return false
        }
        if (!Scheduler.notificationsAllowed(context)) return false
        channel(context)

        val prefs = Prefs(context)
        val model = WidgetModel.parse(prefs.widget)
        val pending = WidgetStore.pending(context)
        val savedViews = SavedViewsCache.parse(prefs.savedViews)
        val slice = model?.let { PinnedViewSlice.resolve(cfg, it, pending, savedViews) }

        val viewTitle = when (cfg.view) {
            PinnedViewConfig.Kind.TODAY -> context.getString(R.string.widget_today)
            PinnedViewConfig.Kind.UPCOMING -> context.getString(R.string.widget_upcoming)
            PinnedViewConfig.Kind.INBOX -> context.getString(R.string.widget_inbox)
            PinnedViewConfig.Kind.PROJECT -> slice?.projectName ?: context.getString(R.string.widget_project)
            PinnedViewConfig.Kind.VIEW -> slice?.projectName ?: cfg.viewName ?: context.getString(R.string.pinned_view_title)
        }
        val countText = slice?.count?.toString() ?: ""

        val emptyOrLockedMessage = when {
            model == null -> context.getString(R.string.widget_open_app)
            model.locked -> context.getString(R.string.pinned_view_locked, slice?.count ?: 0)
            slice?.missingProject == true -> context.getString(R.string.widget_project_choose)
            slice?.rows.isNullOrEmpty() -> when (cfg.view) {
                PinnedViewConfig.Kind.TODAY -> context.getString(R.string.widget_empty)
                PinnedViewConfig.Kind.UPCOMING -> context.getString(R.string.widget_upcoming_empty)
                PinnedViewConfig.Kind.INBOX -> context.getString(R.string.widget_inbox_empty)
                PinnedViewConfig.Kind.PROJECT, PinnedViewConfig.Kind.VIEW -> context.getString(R.string.widget_project_empty)
            }
            else -> null
        }

        val openView = WidgetStore.open(context, cfg.openPath(), CODE_OPEN)
        val openAdd = QuickAddOverlayActivity.open(context, ReminderSchedule.QUICK_ADD_PATH, CODE_ADD)
        val openConfig = PendingIntent.getActivity(
            context, CODE_CONFIG,
            Intent(context, PinnedNotificationActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val previewText = when {
            emptyOrLockedMessage != null -> emptyOrLockedMessage
            else -> {
                val first = slice!!.rows.first()
                val title = first.title ?: context.getString(R.string.widget_untitled)
                val extra = slice.count - 1
                if (extra > 0) "$title · +$extra" else title
            }
        }

        val compact = RemoteViews(context.packageName, R.layout.notification_pinned_compact).apply {
            setTextViewText(R.id.pinned_title, viewTitle)
            setTextViewText(R.id.pinned_count, countText)
            setViewVisibility(R.id.pinned_count, if (countText.isEmpty()) View.GONE else View.VISIBLE)
            setTextViewText(R.id.pinned_preview, previewText)
            setOnClickPendingIntent(R.id.pinned_add, openAdd)
        }

        val pattern = TodayWidget.monthDay()
        val expanded = RemoteViews(context.packageName, R.layout.notification_pinned_expanded).apply {
            setTextViewText(R.id.pinned_title, viewTitle)
            setTextViewText(R.id.pinned_count, countText)
            setViewVisibility(R.id.pinned_count, if (countText.isEmpty()) View.GONE else View.VISIBLE)
            setOnClickPendingIntent(R.id.pinned_header, openView)
            setOnClickPendingIntent(R.id.pinned_add, openAdd)
            setOnClickPendingIntent(R.id.pinned_configure, openConfig)
            removeAllViews(R.id.pinned_rows)

            if (emptyOrLockedMessage != null) {
                setViewVisibility(R.id.pinned_rows, View.GONE)
                setViewVisibility(R.id.pinned_message, View.VISIBLE)
                setTextViewText(R.id.pinned_message, emptyOrLockedMessage)
                setViewVisibility(R.id.pinned_more, View.GONE)
            } else {
                setViewVisibility(R.id.pinned_rows, View.VISIBLE)
                setViewVisibility(R.id.pinned_message, View.GONE)
                val canComplete = model!!.canComplete
                slice!!.rows.forEachIndexed { idx, row ->
                    val rowView = RemoteViews(context.packageName, R.layout.notification_pinned_row)
                    val title = row.title ?: context.getString(R.string.widget_untitled)
                    rowView.setTextViewText(R.id.row_title, title)
                    val meta = rowMeta(row, slice.upcomingDates, pattern)
                    rowView.setTextViewText(R.id.row_meta, meta ?: "")
                    rowView.setViewVisibility(R.id.row_meta, if (meta == null) View.GONE else View.VISIBLE)
                    rowView.setOnClickPendingIntent(R.id.row_body, WidgetStore.open(context, ReminderSchedule.taskPath(row.id), CODE_ROW_OPEN_BASE + idx))
                    rowView.setImageViewResource(R.id.row_check, TodayWidget.circle(row.priority))
                    if (canComplete) {
                        rowView.setViewVisibility(R.id.row_check, View.VISIBLE)
                        rowView.setContentDescription(R.id.row_check, context.getString(R.string.widget_complete, title))
                        rowView.setOnClickPendingIntent(
                            R.id.row_check,
                            completePending(context, idx, row.id, if (slice.upcomingDates) row.date else null),
                        )
                    } else {
                        rowView.setViewVisibility(R.id.row_check, View.INVISIBLE)
                    }
                    addView(R.id.pinned_rows, rowView)
                }
                if (slice.more > 0) {
                    setViewVisibility(R.id.pinned_more, View.VISIBLE)
                    setTextViewText(R.id.pinned_more, context.getString(R.string.widget_more, slice.more))
                    setOnClickPendingIntent(R.id.pinned_more, openView)
                } else {
                    setViewVisibility(R.id.pinned_more, View.GONE)
                }
            }
        }

        val publicText = context.getString(R.string.pinned_view_locked, slice?.count ?: 0)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(viewTitle)
            .setContentText(previewText)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(compact)
            .setCustomBigContentView(expanded)
            .setContentIntent(openView)
            .setPublicVersion(Focus.publicVersion(context, CHANNEL, "$viewTitle · $publicText"))
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(ID, n)
            true
        } catch (e: SecurityException) {
            false
        }
    }

    internal fun rowMeta(row: WidgetModel.Row, upcomingDates: Boolean, pattern: String): String? {
        val bits = ArrayList<String>(2)
        if (upcomingDates && row.date != null) bits += TodayWidget.shortDate(row.date, pattern)
        else if (row.overdue && row.date != null) bits += TodayWidget.shortDate(row.date, pattern)
        if (row.time != null) bits += row.time
        else if (bits.isEmpty() && row.project != null) bits += row.project
        return bits.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    private fun completePending(context: Context, index: Int, taskId: String, date: String?): PendingIntent {
        val intent = Intent(context, PinnedNotificationReceiver::class.java)
            .setAction(ACTION_COMPLETE)
            .putExtra(EXTRA_TASK_ID, taskId)
            .apply { if (date != null) putExtra(EXTRA_DATE, date) }
            .setData(Uri.parse("opentodo-pinned-complete:$taskId/${date ?: ""}"))
        return PendingIntent.getBroadcast(
            context, CODE_ROW_COMPLETE_BASE + index, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

/** Handles one-tap task completion directly from the pinned view notification. */
class PinnedNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != PinnedNotification.ACTION_COMPLETE) return
        val taskId = intent.getStringExtra(PinnedNotification.EXTRA_TASK_ID) ?: return
        val date = intent.getStringExtra(PinnedNotification.EXTRA_DATE)
        val prefs = Prefs(context)
        val model = WidgetModel.parse(prefs.widget)
        when {
            model != null && model.canComplete && date != null && model.row(taskId, date) != null ->
                WidgetStore.complete(context, taskId, date)
            model != null && model.canComplete && model.row(taskId, null) != null ->
                WidgetStore.complete(context, taskId, null)
            else -> {
                // Task lives only in a custom saved view (not in Today/Inbox/Projects/Upcoming):
                // mark pending locally so the pinned notification updates immediately and queue completion.
                prefs.widgetPending = WidgetPending.toJson(
                    WidgetPending.add(WidgetPending.parse(prefs.widgetPending), taskId, System.currentTimeMillis()),
                )
                prefs.queueWidgetCompletion(taskId)
                PinnedNotification.refreshIfActive(context)
                HiddenRun.enqueueWidgetRun(context)
            }
        }
    }
}
