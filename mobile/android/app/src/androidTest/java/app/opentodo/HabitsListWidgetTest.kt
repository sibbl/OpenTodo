package app.opentodo

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.view.View
import android.widget.FrameLayout
import android.widget.ListView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HabitsListWidgetTest {
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.S)
    @Test fun restoredRowsAndCountFollowTheSameCheckAndLock() {
        resetApp()
        val manager = AppWidgetManager.getInstance(context)
        shell("appwidget grantbind --package ${context.packageName} --user ${android.os.Process.myUserHandle().hashCode()}")
        ActivityScenario.launch(ComponentActivity::class.java).use { home ->
            val hostId = 4267
            lateinit var host: AppWidgetHost
            lateinit var view: AppWidgetHostView
            var id = 0
            home.onActivity {
                host = AppWidgetHost(context, hostId)
                host.startListening()
                id = host.allocateAppWidgetId()
                assertTrue(manager.bindAppWidgetIdIfAllowed(id, ComponentName(context, HabitsListWidget::class.java)))
                view = host.createView(context, id, manager.getAppWidgetInfo(id))
                it.setContentView(view)
            }
            fun rows() = view.findViewById<ListView>(R.id.list)
            fun shows(check: Boolean, title: String): Boolean {
                var found = false
                home.onActivity {
                    val list = rows() ?: return@onActivity
                    val label = context.getString(if (check) R.string.widget_habit_uncheck else R.string.widget_habit_check, title)
                    found = (0 until list.childCount).any { i ->
                        list.getChildAt(i).findViewById<View>(R.id.check)?.contentDescription == label
                    }
                }
                return found
            }
            fun publish(at: Long, checked: Boolean, locked: Boolean = false) {
                val habits = (1..40).joinToString(",") {
                    """{"id":"h$it","title":"Walk $it","checked":${it == 1 && checked}}"""
                }
                WidgetStore.publish(context, """{"updatedAt":$at,"today":"${java.time.LocalDate.now()}","count":0,
                    "tasks":[],"locked":$locked,"actions":["habit-check"],"habits":[$habits]}""")
            }
            try {
                publish(1, false)
                waitUntil("first row") { shows(false, "Walk 1") }
                home.onActivity { rows().setSelection(39) }
                waitUntil("last row") { shows(false, "Walk 40") }
                home.onActivity { rows().setSelection(0) }
                waitUntil("back to top") { shows(false, "Walk 1") }
                home.onActivity {
                    it.setContentView(FrameLayout(it))
                    host.stopListening()
                    host = object : AppWidgetHost(context, hostId) {
                        override fun onCreateView(context: Context, appWidgetId: Int, appWidget: AppWidgetProviderInfo) = view
                    }
                    host.startListening()
                }
                publish(2, true)
                InstrumentationRegistry.getInstrumentation().waitForIdleSync()
                home.onActivity { it.setContentView(host.createView(context, id, view.appWidgetInfo)) }
                waitUntil("new count") {
                    var count = ""
                    home.onActivity { count = view.findViewById<TextView>(R.id.count)?.text.toString() }
                    count == "1/40"
                }
                waitUntil("checked row after restoring") { shows(true, "Walk 1") }
                // A new day must update the header and the actual launcher rows together,
                // without logging anything or fetching a replacement handover.
                val today = java.time.LocalDate.now()
                val yesterday = today.minusDays(1)
                Prefs(context).widget = """{"updatedAt":2,"today":"$yesterday","dayStart":0,"count":0,"tasks":[],"actions":["habit-check"],
                    "habits":[{"id":"h1","title":"Walk 1","checked":true},
                    {"id":"h2","title":"Walk 2","checked":true,"checkedOn":"$yesterday","cycleEnd":"$today"}]}"""
                home.onActivity { BootReceiver().onReceive(context, android.content.Intent(android.content.Intent.ACTION_TIMEZONE_CHANGED)) }
                waitUntil("only the weekly row stays checked") {
                    var count = ""
                    home.onActivity { count = view.findViewById<TextView>(R.id.count)?.text.toString() }
                    count == "1/2" && shows(false, "Walk 1") && shows(true, "Walk 2")
                }
                publish(3, false, locked = true)
                waitUntil("no habit rows when locked") {
                    var empty = false
                    home.onActivity { empty = rows()?.count == 0 && view.findViewById<View>(R.id.message)?.isShown == true }
                    empty
                }
            } finally {
                home.onActivity { host.deleteAppWidgetId(id); host.stopListening() }
                resetApp()
            }
        }
    }
}
