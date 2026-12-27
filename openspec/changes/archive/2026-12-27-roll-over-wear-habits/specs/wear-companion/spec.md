## ADDED Requirements

### Requirement: Watch habit actions follow the displayed cycle

The watch SHALL expire daily checks on the logical date change, retain a completed longer cycle through its last day, and use the original date for Undo. It SHALL use only the engine’s published dates and local time when offline. When the watch reconnects, its dated actions SHALL converge through the phone’s operation log. An avoidance habit SHALL have no check-in control.

#### Scenario: A cached daily check
- **WHEN** a watch surface reads yesterday’s snapshot after the configured day start
- **THEN** a daily check is open and the next tap checks the new date even if the earlier action is still queued

#### Scenario: A completed weekly check
- **WHEN** a person undoes a weekly check before the next week
- **THEN** the watch names the day of the check and the next week starts open

#### Scenario: The local date moves back
- **WHEN** a traveller moves to an earlier date within the week
- **THEN** a weekly check made on or before that date is still checked and a future check is hidden
