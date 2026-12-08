package app.opentodo

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import app.opentodo.kit.Kit
import app.opentodo.kit.KitTheme
import app.opentodo.kit.ProvideKit
import app.opentodo.kit.Sheet
import app.opentodo.kit.ThemeStore
import app.opentodo.kit.Tokens

/**
 * Native Kit configuration sheet for the pinned interactive view notification
 * (android-pinned-view-notification D3): turn the notification on/off and choose which view
 * (Today, Upcoming, Inbox, or a Project) stays pinned in the notification shade.
 */
class PinnedNotificationActivity : ComponentActivity() {
    private var pendingEnable: PinnedViewConfig? = null

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val cfg = pendingEnable
        pendingEnable = null
        if (granted && cfg != null) {
            PinnedNotification.saveAndRefresh(this, cfg.copy(enabled = true))
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Launcher shortcut creation returns an intent that opens this configuration sheet.
        if (intent?.action == Intent.ACTION_CREATE_SHORTCUT) {
            val launch = Intent(this, PinnedNotificationActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            @Suppress("DEPRECATION")
            val out = Intent()
                .putExtra(Intent.EXTRA_SHORTCUT_INTENT, launch)
                .putExtra(Intent.EXTRA_SHORTCUT_NAME, getString(R.string.pinned_view_title))
                .putExtra(
                    Intent.EXTRA_SHORTCUT_ICON_RESOURCE,
                    Intent.ShortcutIconResource.fromContext(this, R.drawable.ic_shortcut_today),
                )
            setResult(RESULT_OK, out)
            finish()
            return
        }

        WindowCompat.setDecorFitsSystemWindows(window, false)
        val prefs = Prefs(this)
        val initial = PinnedNotification.config(this)
        val model = WidgetModel.parse(prefs.widget)
        val savedViews = if (model?.locked == false) SavedViewsCache.parse(prefs.savedViews) else emptyList()
        val theme = KitTheme(object : ThemeStore {
            override fun load() = prefs.theme
            override fun save(json: String) { prefs.theme = json }
        })

        setContentView(
            ComposeView(this).apply {
                setContent {
                    ProvideKit(theme) {
                        PinnedNotificationSheet(
                            initial = initial,
                            model = model,
                            savedViews = savedViews,
                            onDismiss = { finish() },
                            onApply = { next ->
                                if (next.enabled && !Scheduler.notificationsAllowed(this@PinnedNotificationActivity) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    pendingEnable = next
                                    askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    PinnedNotification.saveAndRefresh(this@PinnedNotificationActivity, next)
                                    finish()
                                }
                            },
                        )
                    }
                }
            },
        )
    }
}

@Composable
private fun PinnedNotificationSheet(
    initial: PinnedViewConfig,
    model: WidgetModel?,
    savedViews: List<SavedViewSnapshot>,
    onDismiss: () -> Unit,
    onApply: (PinnedViewConfig) -> Unit,
) {
    val kit = Kit.current
    // Default to enabled when opening the sheet so turning it on is one tap; users can toggle it off here.
    var enabled by remember { mutableStateOf(true) }
    var view by remember { mutableStateOf(initial.view) }
    var projectId by remember { mutableStateOf(initial.projectId) }
    var viewId by remember { mutableStateOf(initial.viewId) }
    var viewName by remember { mutableStateOf(initial.viewName) }
    val projects = remember(model) { model?.pickable().orEmpty() }

    Sheet(
        onDismiss = onDismiss,
        header = {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = stringResource(R.string.pinned_view_title),
                    modifier = Modifier.weight(1f),
                    style = kit.text(Tokens.Type.TITLE, "textStrong"),
                )
                Box(
                    Modifier
                        .clip(RoundedCornerShape(Tokens.Radius.CONTROL.dp))
                        .background(kit.color("accent"))
                        .clickable(
                            remember { MutableInteractionSource() },
                            kit.ripple,
                            role = Role.Button,
                            onClick = {
                                onApply(
                                    PinnedViewConfig(
                                        enabled = enabled,
                                        view = view,
                                        projectId = if (view == PinnedViewConfig.Kind.PROJECT) projectId else null,
                                        viewId = if (view == PinnedViewConfig.Kind.VIEW) viewId else null,
                                        viewName = if (view == PinnedViewConfig.Kind.VIEW) viewName else null,
                                    ),
                                )
                            },
                        )
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    BasicText(stringResource(android.R.string.ok), style = kit.text(Tokens.Type.H3, "onAccent"))
                }
            }
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
        ) {
            val cardShape = RoundedCornerShape(Tokens.Radius.SURFACE.dp)
            // Enable / disable switch row
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(kit.color("raised"))
                    .border(1.dp, kit.color("borderSoft"), cardShape)
                    .clickable(remember { MutableInteractionSource() }, kit.ripple, role = Role.Switch, onClick = { enabled = !enabled })
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = stringResource(R.string.pinned_view_enable),
                    modifier = Modifier.weight(1f),
                    style = kit.text(Tokens.Type.PROSE, "textStrong"),
                )
                KitToggle(checked = enabled)
            }

            Spacer(Modifier.height(14.dp))
            BasicText(
                text = stringResource(R.string.pinned_view_choose),
                modifier = Modifier.padding(bottom = 6.dp),
                style = kit.text(Tokens.Type.HINT, "muted"),
            )

            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(kit.color("raised"))
                    .border(1.dp, kit.color("borderSoft"), cardShape),
            ) {
                PinnedOptionRow(
                    label = stringResource(R.string.widget_today),
                    selected = view == PinnedViewConfig.Kind.TODAY,
                    onClick = { view = PinnedViewConfig.Kind.TODAY; projectId = null; viewId = null; viewName = null; enabled = true },
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(kit.color("borderSoft")))
                PinnedOptionRow(
                    label = stringResource(R.string.widget_upcoming),
                    selected = view == PinnedViewConfig.Kind.UPCOMING,
                    onClick = { view = PinnedViewConfig.Kind.UPCOMING; projectId = null; viewId = null; viewName = null; enabled = true },
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(kit.color("borderSoft")))
                PinnedOptionRow(
                    label = stringResource(R.string.widget_inbox),
                    selected = view == PinnedViewConfig.Kind.INBOX,
                    onClick = { view = PinnedViewConfig.Kind.INBOX; projectId = null; viewId = null; viewName = null; enabled = true },
                )
                for (sv in savedViews) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(kit.color("borderSoft")))
                    PinnedOptionRow(
                        label = "★ ${sv.name}",
                        selected = view == PinnedViewConfig.Kind.VIEW && viewId == sv.id,
                        onClick = { view = PinnedViewConfig.Kind.VIEW; viewId = sv.id; viewName = sv.name; projectId = null; enabled = true },
                    )
                }
                for (proj in projects) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(kit.color("borderSoft")))
                    PinnedOptionRow(
                        label = "#${proj.name ?: ""}",
                        selected = view == PinnedViewConfig.Kind.PROJECT && projectId == proj.id,
                        onClick = { view = PinnedViewConfig.Kind.PROJECT; projectId = proj.id; viewId = null; viewName = null; enabled = true },
                    )
                }
            }
        }
    }
}

@Composable
private fun KitToggle(checked: Boolean) {
    val kit = Kit.current
    val track = if (checked) kit.color("accent") else kit.color("border")
    val thumb = kit.color("onAccent")
    Box(
        Modifier
            .width(42.dp)
            .height(24.dp)
            .clip(CircleShape)
            .background(track)
            .padding(2.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(20.dp).clip(CircleShape).background(thumb))
    }
}

@Composable
private fun PinnedOptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val kit = Kit.current
    val accent = kit.color("accent")
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Tokens.Size.PHONE_ROW.dp)
            .background(if (selected) kit.color("selectedRow") else Color.Transparent)
            .clickable(remember { MutableInteractionSource() }, kit.ripple, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = label,
            modifier = Modifier.weight(1f),
            style = kit.text(Tokens.Type.PROSE, if (selected) "textStrong" else "text"),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (selected) {
            Spacer(Modifier.width(12.dp))
            Canvas(Modifier.size(18.dp)) {
                val p = androidx.compose.ui.graphics.Path().apply {
                    moveTo(size.width * 0.18f, size.height * 0.52f)
                    lineTo(size.width * 0.42f, size.height * 0.76f)
                    lineTo(size.width * 0.84f, size.height * 0.26f)
                }
                drawPath(p, accent, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}
