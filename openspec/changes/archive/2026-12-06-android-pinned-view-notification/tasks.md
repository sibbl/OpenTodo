# Tasks

- [x] Add `PinnedViewConfig` storage in `Prefs.kt` and `PinnedNotification.kt` (model + compact/expanded `RemoteViews` rendering + `PinnedNotificationReceiver` completion broadcast)
- [x] Add `PinnedNotificationActivity.kt` (Compose Native Kit `Sheet` toggle & view picker) and `PinnedViewTileService.kt` (Quick Settings Tile)
- [x] Add compact, expanded, and row notification XML layouts and drawables
- [x] Hook `PinnedNotification` into `Widgets.kt` (`redraw`/`clear`), `MainActivity.kt`, `Reminders.kt` (`BootReceiver`), and `AndroidManifest.xml`
- [x] Add localized strings across all 10 Android locales and unit tests (`PinnedNotificationTest.kt`); verify `make android` and `make openspec-validate`
