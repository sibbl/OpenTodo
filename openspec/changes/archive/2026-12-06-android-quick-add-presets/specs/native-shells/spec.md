# Spec Delta

## ADDED Requirements

### Requirement: Configurable Quick add widget and launcher shortcuts
The Android app SHALL allow configuring each **Quick add** home-screen widget instance and creating launcher-bindable **Add task** shortcuts (`ACTION_CREATE_SHORTCUT`) with optional prefill presets: a target workspace, a project, one or more labels, a priority (P1 to P4), a due date (Today or Tomorrow), optional prefill text and an optional custom label. Preset configuration SHALL read only the workspaces, projects and labels published by the web app through `publishWidget` and stored in private device storage; per-widget presets SHALL stay on the device only (never synced as operations) and be forgotten when the widget is removed or the user signs out. While an encrypted account is locked, the web app SHALL omit workspace and label names from the publication, and the configuration screen SHALL ask the user to unlock the app while still allowing a plain Quick add widget or shortcut. Tapping a configured Quick add widget or invoking a configured launcher shortcut SHALL open the web app at `/?add=` with the configured preset parameters; the web app SHALL switch to the specified workspace when known, prefill `QuickAddSheet` with the specified project, labels, priority, due date and text without saving any task until the user submits, and allow removing preset fields or overriding them with typed tokens. Submitting a task created from a preset SHALL write ordinary local-first operations offline and converge through the op log on sync like any other task creation.

#### Scenario: Configure a Quick add widget for a workspace and project
- **WHEN** the user adds a Quick add widget and chooses workspace "Work", project "Backend", label "urgent", priority P1 and due "Today"
- **THEN** the widget displays the chosen preset label on the home screen, and tapping it switches OpenTodo to the "Work" workspace and opens Quick add with "Backend", "urgent", P1 and today's date pre-selected

#### Scenario: Bind a configured Add task shortcut to a launcher gesture
- **WHEN** the user chooses OpenTodo's "Add task" shortcut in a launcher's gesture or shortcut picker, selects workspace "Personal" and label "errands", and confirms
- **THEN** the launcher receives a shortcut intent that opens OpenTodo directly into Quick add with workspace "Personal" and label "errands" prefilled

#### Scenario: Offline capture from a preset
- **WHEN** the device is offline and the user opens a configured Quick add widget, types a title and submits
- **THEN** the task is created locally in the prefilled workspace, project and labels as ordinary op-log operations and converges with other devices on the next sync

#### Scenario: Locked encrypted account
- **WHEN** an encrypted account is locked and the user opens the Quick add configuration screen
- **THEN** no workspace, project or label names are exposed, and the user can still place a default Quick add widget or shortcut
