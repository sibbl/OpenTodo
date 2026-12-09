## MODIFIED Requirements

### Requirement: Floating Quick add overlay from Home Screen shortcut

When the user invokes **Add task** on Android with a server configured, the app SHALL display the web quick-add sheet over the Home Screen, with its input focused and the keyboard raised. The launcher SHALL remain visible until the sheet and its backdrop can appear together. The overlay SHALL follow the system theme and dismiss to the previous screen on Back or an outside tap. When the current session can capture a task, submitting SHALL use the web app’s local-first write path and dismiss the overlay as soon as the local save succeeds. If the running session requires authentication or unlocking, the app SHALL hand off the draft and its shortcut parameters to the main activity. With no server configured the app SHALL open setup.

#### Scenario: Capture a task from the Home Screen without loading the app
- **WHEN** a signed-in user opens **Add task** from the app icon, types "Buy milk tomorrow" and submits
- **THEN** the panel saves "Buy milk" due tomorrow and dismisses to the launcher on acknowledgement of the local save

#### Scenario: Dismiss overlay back to Home Screen
- **WHEN** the user taps outside the sheet or presses Back with no picker open
- **THEN** the overlay closes to the Home Screen without leaving an entry in Recents

#### Scenario: Offline capture converges on sync
- **WHEN** the user submits a task through the overlay while offline
- **THEN** the panel closes on successful local capture and the operation syncs once connectivity returns

#### Scenario: Encrypted account preserves typed text
- **WHEN** the overlay encounters a locked session
- **THEN** the main app receives the current draft and shortcut destination for the user to continue after unlocking

#### Scenario: Open a project shortcut
- **WHEN** the user opens a shortcut with a saved project and draft, including on a server that processes the project link before the capture request
- **THEN** the sheet opens with the draft and submitting it creates the task in the saved project

#### Scenario: Local save fails
- **WHEN** the web engine cannot save the submitted task locally
- **THEN** the sheet remains open and the draft is available for retry
