# Design

## Context

A launcher check can reach the server while the Android alarm list still reflects the state before the tap. Removing a notification already on screen does nothing for a later alarm. A reminder ID can also be reused for the following day.

## Goals / Non-Goals

Keep answered time reminders quiet across local alarms and push. Leave notifications for open habits intact. No changes to the way the app records checks or schedules recurrence.

## Decisions

1. Check the existing private habit publication immediately before posting. Compare the scheduled instant in the phone's zone with the logical date and check interval supplied by the engine. A pending tap alone cannot silence an alert. Missing evidence leaves the reminder eligible.
2. Keep the push and local paths together. Suppressed deliveries do not count as shown and cannot cancel the alarm for another date. Discard a queued alarm broadcast if its ID now resolves to a future firing.
3. Refresh the schedule before a background widget run finishes. Waiting an arbitrary time for a debounced publication still leaves a race.

## Risks / Trade-offs

The phone can act only on checks it has received. A later publication including an Undo replaces that evidence. No new fields, permissions, storage, network calls, dependencies or visible layout. No material container or runtime memory impact.
