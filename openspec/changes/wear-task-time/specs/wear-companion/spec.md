## ADDED Requirements

### Requirement: Select an exact due time on Wear OS

The shared watch composer SHALL offer presets, a native hour and minute picker using the watch clock format, and a way to clear the time. The user MAY adjust the watch presets locally. The choices SHALL work offline. Changing a preset SHALL affect only future selections on this watch. Saving SHALL send the selected date and time through the existing phone write path, retaining queued values across retries. The normal due-field operation SHALL converge across devices.

#### Scenario: Add at a preset time
- **WHEN** a person chooses a preset without selecting a date
- **THEN** the draft shows Today and the selected local time, and saving creates one dated task with that time

#### Scenario: Edit only the time
- **WHEN** a person changes a task scheduled for tomorrow at noon to 14:35 and saves
- **THEN** the task stays on tomorrow at 14:35 and the edit includes only the changed due field

#### Scenario: Preserve or remove a time
- **WHEN** a person changes the date of a timed task
- **THEN** its time stays selected until the person clears it or chooses No date
- **AND** clearing the time keeps the date, while No date clears both

#### Scenario: Cancel or revisit
- **WHEN** a person opens the native picker for a task set to 00:00 and goes back without confirming
- **THEN** the picker starts at midnight and the original draft survives without a write

#### Scenario: Retry a timed save
- **WHEN** a timed task is queued while the phone is disconnected and the same request is delivered again
- **THEN** the original schedule and request identifier survive and a second task is never created

### Requirement: Flexible day parts
The watch SHALL offer Morning and Afternoon when day parts are enabled, Evening, Any time and exact times, matching Do on. A flexible part SHALL carry no clock time. Changing between a part and an exact time SHALL preserve the date and replace the earlier selection. Choices SHALL survive offline delivery and converge through the usual due, day_part and evening operations.

#### Scenario: Morning without a fixed hour
- **WHEN** a person chooses Tomorrow and Morning
- **THEN** the phone saves a task for tomorrow morning with no clock time, and the watch shows Morning when reopened

#### Scenario: Switch to an exact time
- **WHEN** the person replaces Morning with 14:35
- **THEN** the task keeps tomorrow and clears its day part
