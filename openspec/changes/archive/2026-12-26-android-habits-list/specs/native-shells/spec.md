## ADDED Requirements

### Requirement: Habits list widget
The launcher SHALL offer a separate scrolling Habits widget using published rows and the same dated, offline check-in as the single Habit widget. Locked accounts SHALL expose no titles or check-in controls.

#### Scenario: Check in from a row
- **WHEN** a person taps the check button beside a habit
- **THEN** the engine records that habit for the displayed day and syncs the operation when connected

#### Scenario: The launcher restores the list after a check-in
- **WHEN** a launcher reuses its widget view after the published habit state changes
- **THEN** the count and check-in controls show the same state and a lock removes all habit rows
