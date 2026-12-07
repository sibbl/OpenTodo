# Spec Delta

## ADDED Requirements

### Requirement: Pinned interactive view notification
The Android app SHALL offer an optional ongoing, silent pinned notification displaying a user-selected view (Today, Upcoming, Inbox, or a specific Project) from the last widget publication. The notification SHALL present a compact summary when collapsed (view name, open count, top task preview, and quick-add action) and an interactive list of up to 5 tasks when expanded (with priority completion circles, task titles/details, quick-add, and a configure action to switch views or turn the notification off). Tapping a row's completion circle SHALL optimistically remove the task from the notification and complete it through the web app's op log in a background run, working offline and converging on the next sync. Tapping a row SHALL open that task in the app. While an encrypted account is locked, the notification SHALL show counts only without task titles, project names or completion buttons. The pinned view preference SHALL stay on the device only, restore after reboot or app update, update automatically whenever widget publications change, and clear on sign-out.

#### Scenario: Pin Today view and complete a task from the notification shade
- **WHEN** the user enables the pinned notification for Today and taps the priority circle of the first task in the expanded notification
- **THEN** the task disappears from the pinned notification and count drops immediately, and the web app writes the completion op in a background run so all devices converge on sync

#### Scenario: Switch pinned view without opening the full app
- **WHEN** the user taps the configure icon on the pinned notification and selects Inbox (or a Project)
- **THEN** the pinned notification immediately redraws with the chosen view's tasks

#### Scenario: Locked encrypted account
- **WHEN** an encrypted account is locked while the pinned notification is active
- **THEN** the notification displays only the view name and task count with no task titles or completion circles

#### Scenario: Offline completion from pinned notification
- **WHEN** the device is offline and the user taps a task's completion circle in the pinned notification
- **THEN** the completion is queued locally as an op by the background run and converges with other devices on reconnect
#### Scenario: Pin a custom saved view directly from its in-app menu
- **WHEN** the user opens a saved Custom View (or Today, Upcoming, Inbox, or a Project) in the Android app, opens its page menu, and taps "Pin as notification"
- **THEN** the app immediately pins that exact view as the ongoing interactive notification and updates the menu label to "Unpin notification"
