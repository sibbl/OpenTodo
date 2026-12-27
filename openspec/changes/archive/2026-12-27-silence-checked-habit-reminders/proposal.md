# Proposal

## Why

Android can still show a 20:00 reminder after the widget and the server both show the habit as done. A phone may have armed the alarm before the check reached the local store. A push can also arrive after the check.

## What Changes

- Use the saved habit check for the date of the firing when Android receives a time reminder.
- Keep reminders for other habits, partial amounts, undone checks and later cycles.
- Keep an old alarm broadcast from posting the next occurrence early.

This advances the Android widgets in the native-surfaces work in ROADMAP.md. New settings, layouts, server delivery rules and changes to habit scoring are out of scope.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `native-shells` — Android respects the saved check when a habit reminder arrives.

## Impact

The phone uses the existing private publication. There is no new permission, endpoint, dependency, operation or migration.
