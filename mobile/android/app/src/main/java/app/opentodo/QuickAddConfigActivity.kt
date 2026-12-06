package app.opentodo

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

/**
 * Configures a Quick add home-screen widget (APPWIDGET_CONFIGURE) or creates a
 * launcher-bindable Add task shortcut (ACTION_CREATE_SHORTCUT, e.g. for swipe-up gestures)
 * with optional workspace, project, labels, priority, due date, text and button label
 * (android-quick-add-presets D2, D3).
 */
class QuickAddConfigActivity : AppCompatActivity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private var shortcutMode = false

    private var model: WidgetModel? = null
    private var workspaceId: String? = null
    private var projectId: String? = null
    private var labelIds: MutableList<String> = mutableListOf()
    private var priority: Int? = null
    private var due: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shortcutMode = intent?.action == Intent.ACTION_CREATE_SHORTCUT
        widgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, widgetResult())

        val manager = AppWidgetManager.getInstance(this)
        if (!shortcutMode && manager.getAppWidgetInfo(widgetId)?.provider != ComponentName(this, QuickAddWidget::class.java)) {
            finish()
            return
        }

        val prefs = Prefs(this)
        model = WidgetModel.parse(prefs.widget)
        val existing = if (!shortcutMode) QuickAddPreset.parse(prefs.widgetQuickAdd(widgetId)) else null
        if (existing != null) {
            workspaceId = existing.workspaceId
            projectId = existing.projectId
            labelIds = existing.labelIds.toMutableList()
            priority = existing.priority
            due = existing.due
        }

        val view = LayoutInflater.from(this).inflate(R.layout.activity_quick_add_config, null)
        val notice = view.findViewById<TextView>(R.id.config_notice)
        val rowWorkspace = view.findViewById<View>(R.id.row_workspace)
        val valueWorkspace = view.findViewById<TextView>(R.id.value_workspace)
        val rowProject = view.findViewById<View>(R.id.row_project)
        val valueProject = view.findViewById<TextView>(R.id.value_project)
        val rowLabels = view.findViewById<View>(R.id.row_labels)
        val valueLabels = view.findViewById<TextView>(R.id.value_labels)
        val rowPriority = view.findViewById<View>(R.id.row_priority)
        val valuePriority = view.findViewById<TextView>(R.id.value_priority)
        val rowDue = view.findViewById<View>(R.id.row_due)
        val valueDue = view.findViewById<TextView>(R.id.value_due)
        val inputText = view.findViewById<EditText>(R.id.input_text)
        val inputLabel = view.findViewById<EditText>(R.id.input_label)

        if (existing != null) {
            inputText.setText(existing.text)
            inputLabel.setText(existing.label)
        }

        val m = model
        when {
            m == null -> {
                notice.setText(R.string.widget_open_app)
                notice.visibility = View.VISIBLE
            }
            m.locked -> {
                notice.setText(R.string.quick_add_preset_unlock)
                notice.visibility = View.VISIBLE
            }
        }

        fun refresh() {
            val workspaces = m?.pickableWorkspaces().orEmpty()
            rowWorkspace.visibility = if (workspaces.size > 1) View.VISIBLE else View.GONE
            val wsName = workspaces.firstOrNull { it.id == workspaceId }?.name
            if (workspaceId != null && wsName == null) workspaceId = null
            valueWorkspace.text = wsName ?: getString(R.string.quick_add_preset_current)

            val projects = m?.pickableProjects(workspaceId).orEmpty()
            rowProject.visibility = if (projects.isNotEmpty()) View.VISIBLE else View.GONE
            val projName = projects.firstOrNull { it.id == projectId }?.name
            if (projectId != null && projName == null) projectId = null
            valueProject.text = projName ?: getString(R.string.quick_add_preset_none)

            val labels = m?.pickableLabels(workspaceId).orEmpty()
            rowLabels.visibility = if (labels.isNotEmpty()) View.VISIBLE else View.GONE
            val validIds = labels.map { it.id }.toSet()
            labelIds.retainAll { it in validIds }
            val selectedNames = labels.filter { it.id in labelIds }.mapNotNull { it.name }
            valueLabels.text = if (selectedNames.isEmpty()) getString(R.string.quick_add_preset_none) else selectedNames.joinToString(", ") { "@$it" }

            valuePriority.text = priority?.let { getString(R.string.widget_priority, it) } ?: getString(R.string.quick_add_preset_default)
            valueDue.text = when (due) {
                QuickAddPreset.DUE_TODAY -> getString(R.string.widget_today)
                QuickAddPreset.DUE_TOMORROW -> getString(R.string.widget_tomorrow)
                else -> getString(R.string.quick_add_preset_none)
            }
        }

        rowWorkspace.setOnClickListener {
            val workspaces = m?.pickableWorkspaces().orEmpty()
            val names = arrayOf<CharSequence>(getString(R.string.quick_add_preset_current)) + workspaces.map { it.name ?: "" }.toTypedArray()
            val checked = if (workspaceId == null) 0 else workspaces.indexOfFirst { it.id == workspaceId }.let { if (it >= 0) it + 1 else 0 }
            AlertDialog.Builder(this)
                .setTitle(R.string.quick_add_preset_workspace)
                .setSingleChoiceItems(names, checked) { d, which ->
                    workspaceId = if (which == 0) null else workspaces[which - 1].id
                    refresh()
                    d.dismiss()
                }
                .show()
        }

        rowProject.setOnClickListener {
            val projects = m?.pickableProjects(workspaceId).orEmpty()
            val names = arrayOf<CharSequence>(getString(R.string.quick_add_preset_none)) + projects.map { it.name ?: "" }.toTypedArray()
            val checked = if (projectId == null) 0 else projects.indexOfFirst { it.id == projectId }.let { if (it >= 0) it + 1 else 0 }
            AlertDialog.Builder(this)
                .setTitle(R.string.quick_add_preset_project)
                .setSingleChoiceItems(names, checked) { d, which ->
                    projectId = if (which == 0) null else projects[which - 1].id
                    refresh()
                    d.dismiss()
                }
                .show()
        }

        rowLabels.setOnClickListener {
            val labels = m?.pickableLabels(workspaceId).orEmpty()
            val names = labels.map<WidgetModel.Label, CharSequence> { it.name ?: "" }.toTypedArray()
            val checked = BooleanArray(labels.size) { labels[it].id in labelIds }
            AlertDialog.Builder(this)
                .setTitle(R.string.quick_add_preset_labels)
                .setMultiChoiceItems(names, checked) { _, which, isChecked ->
                    checked[which] = isChecked
                }
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    labelIds = labels.indices.filter { checked[it] }.map { labels[it].id }.toMutableList()
                    refresh()
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }

        rowPriority.setOnClickListener {
            val options = arrayOf<CharSequence>(
                getString(R.string.quick_add_preset_default),
                getString(R.string.widget_priority, 1),
                getString(R.string.widget_priority, 2),
                getString(R.string.widget_priority, 3),
                getString(R.string.widget_priority, 4),
            )
            val checked = priority ?: 0
            AlertDialog.Builder(this)
                .setTitle(R.string.quick_add_preset_priority)
                .setSingleChoiceItems(options, checked) { d, which ->
                    priority = if (which == 0) null else which
                    refresh()
                    d.dismiss()
                }
                .show()
        }

        rowDue.setOnClickListener {
            val options = arrayOf<CharSequence>(
                getString(R.string.quick_add_preset_none),
                getString(R.string.widget_today),
                getString(R.string.widget_tomorrow),
            )
            val checked = when (due) {
                QuickAddPreset.DUE_TODAY -> 1
                QuickAddPreset.DUE_TOMORROW -> 2
                else -> 0
            }
            AlertDialog.Builder(this)
                .setTitle(R.string.quick_add_preset_due)
                .setSingleChoiceItems(options, checked) { d, which ->
                    due = when (which) {
                        1 -> QuickAddPreset.DUE_TODAY
                        2 -> QuickAddPreset.DUE_TOMORROW
                        else -> null
                    }
                    refresh()
                    d.dismiss()
                }
                .show()
        }

        refresh()

        var finished = false
        AlertDialog.Builder(this)
            .setTitle(R.string.quick_add_preset_title)
            .setView(view)
            .setPositiveButton(R.string.quick_add_preset_save) { _, _ ->
                val preset = QuickAddPreset(
                    workspaceId = workspaceId,
                    projectId = projectId,
                    labelIds = labelIds.toList(),
                    priority = priority,
                    due = due,
                    text = inputText.text?.toString().orEmpty().trim(),
                    label = inputLabel.text?.toString().orEmpty().trim(),
                )
                if (shortcutMode) {
                    val launch = WidgetStore.openIntent(this, preset.path())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    val title = preset.displayTitle(m, getString(R.string.widget_quick_add_label))
                    @Suppress("DEPRECATION")
                    val out = Intent()
                        .putExtra(Intent.EXTRA_SHORTCUT_INTENT, launch)
                        .putExtra(Intent.EXTRA_SHORTCUT_NAME, title)
                        .putExtra(
                            Intent.EXTRA_SHORTCUT_ICON_RESOURCE,
                            Intent.ShortcutIconResource.fromContext(this, R.drawable.ic_shortcut_add),
                        )
                    setResult(RESULT_OK, out)
                } else {
                    prefs.setWidgetQuickAdd(widgetId, if (preset.isEmpty()) null else preset.toJson())
                    QuickAddWidget.draw(this, manager, intArrayOf(widgetId))
                    setResult(RESULT_OK, widgetResult())
                }
                finished = true
                finish()
            }
            .setNegativeButton(android.R.string.cancel) { _, _ ->
                finished = true
                finish()
            }
            .setOnDismissListener { if (!finished) finish() }
            .show()
    }

    private fun widgetResult(): Intent = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
}
