# Local combined Habit widgets on 1.24

## Why

OpenTodo 1.24 has habit data and logging, but its web app omits habits from widget publications.

## What Changes

Enable the existing Habit widgets on the local combined Android debug build with the stock server. Keep this change local, outside the upstream roadmap and all pull requests.

## Impact

Only the combined phone build adapts old widget publications and dated habit actions. No server, schema or UI change.

## Follow-up

Keep the combined phone compatible with the 1.29 and 1.30 web engines. A second widget refresh must leave a pending tap intact, and Done from a reminder must sync after a connection outage. These changes remain local to the combined debug build.
