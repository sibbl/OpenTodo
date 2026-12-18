## ADDED Requirements

### Requirement: Render Wear task schedules in the device format

The watch SHALL render task dates in its local short date format and task times in its device clock format. Formatting SHALL preserve the stored calendar day and wall-clock hour, without changing the saved value.

#### Scenario: An existing task has a due date and time

- **WHEN** a task with a due date and time is displayed on the watch
- **THEN** its row uses the watch's date and clock formats
- **AND** opening the date picker displays the local date while retaining the original due-date value
