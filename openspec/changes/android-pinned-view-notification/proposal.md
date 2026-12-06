# Proposal

## Why

People who keep Android's notification shade as their glanceable dashboard want a **pinned, ongoing notification** showing a chosen OpenTodo view (Today, Upcoming, Inbox or a specific Project) that stays compact when collapsed and expands into an interactive task list where they can tick tasks off, open a task, quick-add a new task, or switch the pinned view without leaving their current app.

## What Changes

- Add an ongoing, silent **Pinned view** notification (`PinnedNotification`, channel `pinned-view`, `IMPORTANCE_LOW`) drawn with `NotificationCompat.DecoratedCustomViewStyle` and compact/expanded `RemoteViews`:
  - **Collapsed view**: shows the pinned view's name, open task count badge, next task preview (or empty state), and a quick `+` add button.
  - **Expanded view**: shows the header (view name, count badge, `+` quick add, and `⚙` configure button) plus up to 5 interactive task rows with priority completion circles (one-tap background completion via `WidgetStore.complete` + `HiddenRun`) and row taps opening the task in OpenTodo, plus a `+ N more` footer opening the view.
  - **Locked / E2EE**: shows view name and counts only—never task titles, project names or completion circles.
- Add a native Compose Kit configuration sheet (`PinnedNotificationActivity`, `ProvideKit` + `Sheet`) to turn the pinned notification on/off and pick the view (Today, Upcoming, Inbox, or any published Project). Reachable from the notification's configure button, a Quick Settings Tile (`PinnedViewTileService`), Android App Settings (`APPLICATION_PREFERENCES`), or a launcher shortcut (`CREATE_SHORTCUT`).
- Re-render automatically on every `WidgetStore.redraw` (sync, completion, day rollover), restore after boot/update (`BootReceiver`, `MainActivity`), and clear on sign-out (`WidgetStore.clear`).

Out of scope: iOS pinned view notifications (iOS has no persistent custom notification shade views); writing task ops directly in Kotlin. Nothing is **BREAKING**: no new permissions, no server/API/op-log changes, no third-party dependencies.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `native-shells`: adds a configurable, interactive pinned view notification for Android.

## Impact

- Android: `PinnedNotification.kt`, `PinnedNotificationActivity.kt`, `PinnedViewTileService.kt`, `Prefs.kt`, `Widgets.kt`, `MainActivity.kt`, `Reminders.kt`, `AndroidManifest.xml`, notification layouts & drawables, strings across all 10 locales, and unit tests (`PinnedNotificationTest.kt`).
