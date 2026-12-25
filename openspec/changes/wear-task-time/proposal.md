# Proposal

## Why

The Wear composer lets people choose a date, but a specific time requires typing or dictating it. Editing a task only preserves the old time. Both paths should support one-tap times and exact minute selection.

## What Changes

- Offer quick times and the native Wear time picker when creating or editing a task.
- Start with the four phone Quick Add shortcuts. Allow watch-local adjustments and show each actual time in the watch clock format.
- Keep the selected date on time changes. Clear a time independently or remove both by choosing No date.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `wear-companion` gains due-time selection for new and existing tasks.

## Impact

Advances the wear-companion entry on this branch's ROADMAP. Uses the existing task due field, phone action pipeline and Wear UI dependencies. Support the existing optional Morning, Afternoon and Evening groups. No changes to reminders, recurrence rules, server endpoints, mandatory environment variables or op schema. Support for stock releases without the Wear bridge remains specific to the local combined build.
