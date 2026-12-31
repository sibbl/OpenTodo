# Proposal

## Why

An overnight watch tile can still show a completed daily habit. Using the watch’s current day to undo a check from earlier this week can clear the wrong record.

## What Changes

Show the current cycle on watch surfaces and use the actual date of the check for Undo. Keep the existing watch delivery queue and layout. This advances the ROADMAP.md Habits area and native surfaces. Changes to scoring, authentication, watch pairing or server routes are out of scope.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `wear-companion` — Keep watch check-ins aligned with the phone’s logical day and longer cycles.

## Impact

The engine publishes optional cycle dates. The watch uses these when reading a cached handover. No additional permission, dependency or data migration.
