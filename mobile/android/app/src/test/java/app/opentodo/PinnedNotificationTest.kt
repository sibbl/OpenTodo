package app.opentodo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests for the pinned interactive view notification (android-pinned-view-notification). */
class PinnedNotificationTest {
    private val sampleJson = """
        {
          "updatedAt": 1700000000000,
          "locked": false,
          "count": 7,
          "overdue": 1,
          "actions": ["complete", "complete-on"],
          "tasks": [
            {"id": "t1", "title": "Pay rent", "overdue": true, "date": "2026-04-01", "priority": 1},
            {"id": "t2", "title": "Buy milk", "overdue": false, "time": "14:00", "priority": 2},
            {"id": "t3", "title": "Call mom", "overdue": false},
            {"id": "t4", "title": "Read book", "overdue": false},
            {"id": "t5", "title": "Water plants", "overdue": false},
            {"id": "t6", "title": "Fix bike", "overdue": false},
            {"id": "t7", "title": "Walk dog", "overdue": false}
          ],
          "upcoming": {
            "count": 2,
            "tasks": [
              {"id": "u1", "title": "Dentist", "date": "2026-04-05", "time": "09:30"},
              {"id": "u2", "title": "Flight", "date": "2026-04-06"}
            ]
          },
          "inbox": {
            "count": 1,
            "tasks": [
              {"id": "i1", "title": "Sort receipts"}
            ]
          },
          "projects": [
            {
              "id": "p1",
              "name": "Home",
              "count": 2,
              "tasks": [
                {"id": "pt1", "title": "Paint wall"},
                {"id": "pt2", "title": "Hang frame"}
              ]
            }
          ]
        }
    """.trimIndent()

    @Test fun configRoundTripsAndDefaultsCleanly() {
        val cfg = PinnedViewConfig(enabled = true, view = PinnedViewConfig.Kind.PROJECT, projectId = "p1")
        assertEquals(cfg, PinnedViewConfig.parse(cfg.toJson()))
        assertEquals("/project/p1", cfg.openPath())

        val today = PinnedViewConfig(enabled = true, view = PinnedViewConfig.Kind.TODAY, projectId = "ignored")
        val parsed = PinnedViewConfig.parse(today.toJson())
        assertTrue(parsed.enabled)
        assertEquals(PinnedViewConfig.Kind.TODAY, parsed.view)
        assertNull(parsed.projectId)
        assertEquals("/today", parsed.openPath())
        assertEquals("/upcoming", PinnedViewConfig(true, PinnedViewConfig.Kind.UPCOMING).openPath())
        assertEquals("/inbox", PinnedViewConfig(true, PinnedViewConfig.Kind.INBOX).openPath())
        assertEquals("/projects", PinnedViewConfig(true, PinnedViewConfig.Kind.PROJECT, null).openPath())

        // Malformed or null JSON defaults to disabled Today.
        assertEquals(PinnedViewConfig(), PinnedViewConfig.parse(null))
        assertEquals(PinnedViewConfig(), PinnedViewConfig.parse("not json"))
    }

    @Test fun resolvesTodaySliceWithCapAndPendingCompletions() {
        val model = WidgetModel.parse(sampleJson)!!
        val slice = PinnedViewSlice.resolve(PinnedViewConfig(true, PinnedViewConfig.Kind.TODAY), model, emptySet())
        assertEquals(7, slice.count)
        assertEquals(PinnedViewSlice.MAX_ROWS, slice.rows.size)
        assertEquals(2, slice.more)
        assertFalse(slice.upcomingDates)
        assertEquals("t1", slice.rows.first().id)

        // Pending completion hides the row and decrements count and overflow.
        val after = PinnedViewSlice.resolve(PinnedViewConfig(true, PinnedViewConfig.Kind.TODAY), model, setOf("t1"))
        assertEquals(6, after.count)
        assertEquals(PinnedViewSlice.MAX_ROWS, after.rows.size)
        assertEquals(1, after.more)
        assertEquals("t2", after.rows.first().id)
    }

    @Test fun resolvesUpcomingInboxAndProjectSlices() {
        val model = WidgetModel.parse(sampleJson)!!

        val upcoming = PinnedViewSlice.resolve(PinnedViewConfig(true, PinnedViewConfig.Kind.UPCOMING), model, emptySet())
        assertEquals(2, upcoming.count)
        assertEquals(listOf("u1", "u2"), upcoming.rows.map { it.id })
        assertEquals(0, upcoming.more)
        assertTrue(upcoming.upcomingDates)

        val inbox = PinnedViewSlice.resolve(PinnedViewConfig(true, PinnedViewConfig.Kind.INBOX), model, emptySet())
        assertEquals(1, inbox.count)
        assertEquals(listOf("i1"), inbox.rows.map { it.id })

        val project = PinnedViewSlice.resolve(PinnedViewConfig(true, PinnedViewConfig.Kind.PROJECT, "p1"), model, emptySet())
        assertEquals(2, project.count)
        assertEquals("Home", project.projectName)
        assertFalse(project.missingProject)
        assertEquals(listOf("pt1", "pt2"), project.rows.map { it.id })

        val missing = PinnedViewSlice.resolve(PinnedViewConfig(true, PinnedViewConfig.Kind.PROJECT, "gone"), model, emptySet())
        assertTrue(missing.missingProject)
        assertTrue(missing.rows.isEmpty())
    }

    @Test fun lockedPublicationHidesRowsButKeepsCount() {
        val lockedJson = """{"updatedAt":1700000000000,"locked":true,"count":4,"overdue":1,"tasks":[],"upcoming":{"count":3,"tasks":[]},"inbox":{"count":2,"tasks":[]}}"""
        val model = WidgetModel.parse(lockedJson)!!
        val today = PinnedViewSlice.resolve(PinnedViewConfig(true, PinnedViewConfig.Kind.TODAY), model, emptySet())
        assertEquals(4, today.count)
        assertTrue(today.rows.isEmpty())
        val inbox = PinnedViewSlice.resolve(PinnedViewConfig(true, PinnedViewConfig.Kind.INBOX), model, emptySet())
        assertEquals(2, inbox.count)
        assertTrue(inbox.rows.isEmpty())
        val config = PinnedViewConfig(true, PinnedViewConfig.Kind.VIEW, viewId = "v1", viewName = "Secret name")
        val stale = SavedViewsCache.parse("""[{"id":"v1","name":"Secret name","rows":[{"id":"t1","title":"Secret task"}]}]""")
        val custom = PinnedViewSlice.resolve(config, model, emptySet(), stale)
        assertTrue(custom.rows.isEmpty())
        assertNull(custom.projectName)
        assertNull(PinnedViewSlice.resolve(config, model, emptySet()).projectName)
    }

    @Test fun rowMetaFormatsOverdueUpcomingAndTime() {
        val overdue = WidgetModel.Row(id = "1", title = "A", time = "09:00", date = "2026-04-01", project = null, priority = 0, overdue = true)
        val meta = PinnedNotification.rowMeta(overdue, upcomingDates = false, pattern = "MMM d")
        assertTrue(meta != null && meta.contains("09:00"))

        val plain = WidgetModel.Row(id = "2", title = "B", time = null, date = null, project = null, priority = 0, overdue = false)
        assertNull(PinnedNotification.rowMeta(plain, upcomingDates = false, pattern = "MMM d"))
    }

    @Test fun customSavedViewsRoundTripMergeAndResolve() {
        val cfg = PinnedViewConfig(enabled = true, view = PinnedViewConfig.Kind.VIEW, viewId = "v1", viewName = "Work Focus")
        assertEquals(cfg, PinnedViewConfig.parse(cfg.toJson()))
        assertEquals("/views/v1", cfg.openPath())
        assertEquals("view:v1", cfg.targetKey())

        val incoming = """
            [
              {"id":"v1","name":"Work Focus","count":2,"rows":[
                {"id":"vt1","title":"Ship Wear","priority":1,"overdue":false,"date":"2026-04-05"},
                {"id":"vt2","title":"Write docs","priority":3,"overdue":false}
              ]}
            ]
        """.trimIndent()
        val parsed = SavedViewsCache.parse(incoming)
        assertEquals(1, parsed.size)
        assertEquals(2, parsed[0].count)

        val model = WidgetModel.parse(sampleJson)!!
        val slice = PinnedViewSlice.resolve(cfg, model, setOf("vt1"), parsed)
        assertEquals(1, slice.count)
        assertEquals("Work Focus", slice.projectName)
        assertEquals(listOf("vt2"), slice.rows.map { it.id })

        // Merging a fresh empty snapshot for v1 clears completed rows so the notification stays in sync.
        val merged = SavedViewsCache.snapshot("""[{"id":"v1","name":"Work Focus Renamed","count":0,"rows":[]}]""")
        val afterMerge = SavedViewsCache.parse(merged)
        assertEquals("Work Focus Renamed", afterMerge[0].name)
        assertEquals(0, afterMerge[0].rows.size)
    }

    @Test fun settingsScriptTargetsOnlyTopRightPageOverflowMenus() {
        val js = PinnedNotification.settingsScript(
            title = "Pinned view",
            buttonLabel = "Configure",
            status = "Off",
            pinLabel = "Pin as notification",
            unpinLabel = "Unpin notification",
            activeKey = "",
        )
        assertTrue(js.contains("data-help-screen=\"' + route.help + '\""))
        assertTrue(js.contains("if (p === '/' || p === '/inbox') return { kind: 'inbox'"))
        assertTrue(js.contains("help: 'saved-filter'"))
        assertTrue(js.contains("data-submenu-back"))
        assertTrue(js.contains("[role=\"alertdialog\"]"))
        assertFalse(js.contains("getAttribute('aria-haspopup') === 'menu'"))
    }
}
