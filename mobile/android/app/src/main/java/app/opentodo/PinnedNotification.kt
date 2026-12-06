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
import org.json.JSONObject

/**
 * Configuration of the pinned interactive view notification (android-pinned-view-notification D3).
 * Stored on the device only; never synced. Pure Kotlin for JVM tests.
 */
data class PinnedViewConfig(
    val enabled: Boolean = false,
    val view: Kind = Kind.TODAY,
    val projectId: String? = null,
) {
    enum class Kind(val wire: String) {
        TODAY("today"),
        UPCOMING("upcoming"),
        INBOX("inbox"),
        PROJECT("project"),
        ;

        companion object {
            fun fromWire(s: String?): Kind = entries.firstOrNull { it.wire == s } ?: TODAY
        }
    }

    fun toJson(): String = JSONObject().apply {
        put("enabled", enabled)
        put("view", view.wire)
        if (!projectId.isNullOrEmpty()) put("projectId", projectId)
    }.toString()

    /** The web app route opened by tapping the notification header or "+ N more". */
    fun openPath(): String = when (view) {
        Kind.TODAY -> "/today"
        Kind.UPCOMING -> "/upcoming"
        Kind.INBOX -> "/inbox"
        Kind.PROJECT -> projectId?.takeIf { it.isNotEmpty() }?.let { WidgetAction.projectPath(it) } ?: "/projects"
    }

    companion object {
        fun parse(json: String?): PinnedViewConfig {
            if (json.isNullOrEmpty()) return PinnedViewConfig()
            val o = try { JSONObject(json) } catch (e: Exception) { return PinnedViewConfig() }
            val kind = Kind.fromWire(o.optString("view"))
            val proj = if (o.isNull("projectId")) null else o.optString("projectId").take(200).ifEmpty { null }
            return PinnedViewConfig(
                enabled = o.optBoolean("enabled", false),
                view = kind,
                projectId = if (kind == Kind.PROJECT) proj else null,
            )
        }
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

        fun resolve(config: PinnedViewConfig, model: WidgetModel, pending: Set<String>): PinnedViewSlice = when (config.view) {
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
        }
    }

    /**
     * Document-start script for the visible app (`MainActivity`): renders a native-styled
     * Settings section for Pinned view inside Settings → Notifications and Settings → Capture →
     * Quick add so the user can configure or toggle it directly from the app.
     */
    fun settingsScript(title: String, buttonLabel: String, status: String): String {
        val qTitle = JSONObject.quote(title)
        val qBtn = JSONObject.quote(buttonLabel)
        val qStatus = JSONObject.quote(status)
        return """
            (function () {
              if (window.__opentodoPinnedSettings) return;
              window.__opentodoPinnedSettings = true;
              var curStatus = $qStatus;
              window.__opentodoPinnedUpdate = function (s) {
                curStatus = String(s || '');
                document.querySelectorAll('[data-opentodo-pinned-status]').forEach(function (el) { el.textContent = curStatus; });
              };
              function shouldShow() {
                var p = location.pathname || '';
                if (p.indexOf('/settings/notifications') === 0 || p.indexOf('/settings/capture/quick-add') === 0) return true;
                return !!document.querySelector('[data-testid="quick-add-notification"], [data-testid="location-reminders-settings"]');
              }
              function mount() {
                if (!shouldShow()) return;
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
              function start() {
                mount();
                new MutationObserver(mount).observe(document.documentElement, { childList: true, subtree: true });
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
        val slice = model?.let { PinnedViewSlice.resolve(cfg, it, pending) }

        val viewTitle = when (cfg.view) {
            PinnedViewConfig.Kind.TODAY -> context.getString(R.string.widget_today)
            PinnedViewConfig.Kind.UPCOMING -> context.getString(R.string.widget_upcoming)
            PinnedViewConfig.Kind.INBOX -> context.getString(R.string.widget_inbox)
            PinnedViewConfig.Kind.PROJECT -> slice?.projectName ?: context.getString(R.string.widget_project)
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
                PinnedViewConfig.Kind.PROJECT -> context.getString(R.string.widget_project_empty)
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
        WidgetStore.complete(context, taskId, date)
    }
}
