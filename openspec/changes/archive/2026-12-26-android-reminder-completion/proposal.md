# Proposal

## Why

Android removes a reminder when Done is tapped, but can leave the save waiting behind other work. It also leaves related notifications visible after the app has checked in the habit.

## What Changes

- Request immediate work for Done, save through the web engine and retry the sync separately after a local save.
- Use the existing withdrawal message to close delivered reminders answered by a completion, including an urgent alarm. Preserve unrelated and later firings.
- Verify delivery, retry and withdrawal in the web engine and on Android.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `native-shells` covers Android delivery of Done and removal of answered reminders.

## Impact

This follows up on Android reminder actions and the urgent alarms work in ROADMAP.md. It adds no route, dependency, op field, layout or server setting. Push transport and new notification controls are out of scope.
