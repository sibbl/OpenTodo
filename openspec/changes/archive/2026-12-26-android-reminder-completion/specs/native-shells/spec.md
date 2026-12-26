## MODIFIED Requirements

### Requirement: Withdrawn reminders close on the iPhone
The web app SHALL hand a shell that lists `withdraw-reminders` the reminders of tasks completed in the last 7 days, each with the time of its task's completion (for a repeating task, the completion of its occurrence), with every hand-over of the schedule, in the visible app and in a background refresh. The iPhone shell SHALL remove each delivered reminder notification of those reminders that was shown at or before that completion, and SHALL stop an urgent reminder's alarm that rings for one. A notification shown after the completion and every other notification SHALL stay. Nothing SHALL be sent through the push relay, which stays content-free. Offline, the withdrawal follows the completion once the iPhone's web app has synced it; handing the same withdrawals again removes nothing more.

#### Scenario: Completed on the computer
- **WHEN** a reminder for "Call the dentist" shows on the iPhone and the user completes the task on a computer
- **THEN** the iPhone's notification is gone once the app has synced, in front or at its next background refresh, and its Done can no longer complete the task again

#### Scenario: A repeating task
- **WHEN** the user completes today's occurrence of a daily task on a computer and tomorrow's reminder later shows on the iPhone
- **THEN** today's notification is removed and tomorrow's stays

#### Scenario: Urgent alarm ringing
- **WHEN** an urgent reminder rings as an alarm on the iPhone and another member completes the shared task
- **THEN** the alarm stops once the app has synced the completion

#### Scenario: A shell without the capability
- **WHEN** the web app runs in a browser or a shell without `withdraw-reminders`
- **THEN** it hands over no withdrawals

## ADDED Requirements

### Requirement: Android applies Done promptly and closes answered reminders

Android SHALL request expedited execution of a reminder's Done action with ordinary work as a fallback. The web engine SHALL record the completion through the usual operations, including one check-in for a habit. Offline, a locally saved action SHALL sync on reconnect without repeating Done. Android SHALL consume the existing dated withdrawals in the app and during a background run. A matching notification shown at or before the completion SHALL close along with its urgent alarm. Other notifications and later firings SHALL stay. Synced changes SHALL converge on every device using the operation log.

#### Scenario: Done with a disconnected server
- **WHEN** the phone saves a habit check-in from a notification and cannot send the operation
- **THEN** a connected refresh sends the pending operations without applying another check-in

#### Scenario: Check in through another surface
- **WHEN** the app receives a completion for a habit with a delivered reminder
- **THEN** the phone closes the matching answered notification even if it came from push

#### Scenario: Repeating reminder
- **WHEN** a later firing of the same reminder is on screen when an older completion arrives
- **THEN** the later notification stays
