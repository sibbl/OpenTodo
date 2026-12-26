# Design

## Context

Android's Done button removes a notification immediately. An ordinary background job can start late. A local save can outlive the WebView while its operations wait to sync. The web engine already publishes dated withdrawals to shells that request them.

## Goals / Non-Goals

Start Done promptly, save it once through the existing operation log, and close answered reminders in Android. Keep the current reminder controls, transport and recurrence rules.

## Decisions

1. Use expedited WorkManager work for Done with normal fallback. Keep the first exchange guard against a stale series. After a successful local save, schedule connected sync work when operations are pending. Scope work to its original server.
2. Advertise the existing withdrawal capability in the foreground and background. Validate the existing bounded payload and compare each active notification's reminder id and firing time with its completion. Include urgent alarms, keep later firings and avoid changing the next alarm.
3. Apply the same rule to a push notification when local scheduled alerts are off. Keep hidden action handling on the configured origin and use the app's existing habit operations.

There are no new op fields, schema changes, dependencies, new destinations or screens. Runtime cost is bounded by the existing withdrawal list and Android's active notifications. Container size is effectively unchanged.

## Risks / Trade-offs

Android can exhaust the expedited quota. Fallback work still runs. A disconnected phone cannot reach the server immediately. Retrying just sync preserves the original amount step and later corrections.
