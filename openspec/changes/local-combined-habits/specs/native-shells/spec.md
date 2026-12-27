## ADDED Requirements

### Requirement: Local combined Android Habit compatibility
The local combined debug shell SHALL supplement older unlocked widget publications using the shared habit projection and SHALL leave publications containing habits untouched.

#### Scenario: An older app publishes its widgets
- **WHEN** the unlocked 1.24 web app publishes a snapshot without habits
- **THEN** the phone includes current habits from the local database, even offline

#### Scenario: Lock or sign out
- **WHEN** the account locks or clears its widgets while a read is pending
- **THEN** no late read can republish private habit data

#### Scenario: A dated check-in
- **WHEN** a background run handles a habit action on 1.24
- **THEN** it uses the running web app's habit actions and op log and acknowledges only a confirmed result, leaving failed saves to the worker retry policy

### Requirement: Local combined watch schedule edits

The combined debug phone SHALL deliver watch schedule edits through the signed-in web engine even on a supported stock release without the Wear action handler. An unavailable engine SHALL leave the request queued for retry. A repeated request SHALL preserve intervening edits and the normal operation log SHALL converge on sync.

#### Scenario: Schedule an existing task
- **WHEN** a watch edits a task time and the stock engine is unlocked
- **THEN** the phone applies the selected fields once, acknowledges the request and refreshes the snapshot

### Requirement: Check-ins in the combined app survive overlapping refreshes

The combined phone SHALL continue a dated tap across later unlocked widget publications in the same session. A lock, sign-out or native habit publication SHALL still stop compatibility writes. The phone SHALL confirm the exact date, action and amount and remove answered reminders before the run ends. Offline, a saved widget or reminder action SHALL request sync on reconnect without replaying the action. The normal op log SHALL converge on other devices.

#### Scenario: Another refresh during loading
- **WHEN** another unlocked widget snapshot arrives while the habit actions load
- **THEN** the requested check is saved once and shown on the widget

#### Scenario: Done without sync
- **WHEN** Done records a local check and the server is unreachable
- **THEN** only the pending operations are retried on reconnect

#### Scenario: Done finishes before the first widget update
- **WHEN** a background Done saves a habit while the first unlocked publication is still loading
- **THEN** the phone hands over the check and closes its answered reminders before the run finishes
