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
