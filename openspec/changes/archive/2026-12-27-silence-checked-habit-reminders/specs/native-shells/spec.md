## ADDED Requirements

### Requirement: Android respects saved checks when delivering habit reminders

When the latest saved habit publication covers the scheduled time of a reminder with a check, Android SHALL suppress that reminder from both local alarms and push, including offline. It SHALL use the published logical day and cycle, including corrections received through normal sync. Suppression SHALL leave the operation log, other habits, partial amounts and later cycles alone. A stale alarm broadcast SHALL NOT show a replacement firing early.

#### Scenario: Check before the evening reminder

- **WHEN** a person checks Read and Fruit from the widget before 20:00 and the phone still has their old 20:00 alarms
- **THEN** neither reminder appears at 20:00, even without a connection, and another open habit still reminds

#### Scenario: An old push arrives

- **WHEN** a push for a completed habit arrives after the phone has scheduled tomorrow's reminder
- **THEN** the phone stays quiet and keeps tomorrow's reminder

#### Scenario: A correction or a partial step

- **WHEN** the saved check has been undone or the saved amount still falls short of its goal
- **THEN** Android allows the pending reminder for that habit
