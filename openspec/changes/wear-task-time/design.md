# Design

## Context

The Wear app uses one composer for create and edit. Today it sends a Quick Add line on creation. Edits carry a due date, a time and the set of fields the user changed. The phone's LineDatePicker offers 09:00, 12:00, 17:00 and 20:00. Day parts such as Morning are categories, not configurable clock times.

## Goals / Non-Goals

Offer fast and precise scheduling on a round display. Preserve the existing phone queue, account scope, task identifiers and voice flow. Leave reminders and account settings alone.

## Decisions

1. Compare A (separate Date and Time rows) and B (one When row) in Proposals/wear-task-time in the current workbench. Use the selected option A for one-tap access to Time. Reuse the composer row and picker menu. Follow “The control for a setting” and “Close or Done” in the design patterns. Keep one scroll region and the existing Save action.
2. Show four shortcuts initialized from the phone's Quick Add defaults, formatted per watch settings. Allow editing these four device preferences with the same Wear Material 3 time picker. Choosing Custom time stages a single time. Back discards an unconfirmed selection. Use local HH:mm values without converting through an instant.
3. Start with the task's current date and time. A time on an undated draft selects Today. Clearing the date clears the time. A date change keeps the time. Send the date and time as a pair and include due in the edit mask only if that pair changed. For timed captures include an explicit resolved calendar date and clock time in the existing Quick Add input to avoid moving the date on delayed delivery. Leave untimed input unchanged.
4. Keep task writes in the authenticated phone engine. Use its existing capture and edit paths. The combined build's stable-server adapter belongs only on its local branch. Verify that a stock web engine can acknowledge edits before reporting them saved.

5. Follow the existing Do on choices. Carry the day part separately from the local time. Publish it on unlocked widget rows and use the account preference for Morning and Afternoon. For day-part creation send a structured Wear action so that the engine sets the pairing regardless of parser language. Day parts and exact times are mutually exclusive. The web engine owns validation, permissions, field pairing and persistence.

## Risks / Trade-offs

A time in the dictated title may conflict with an explicit selection. Test the actual parser and make the explicit choice authoritative. A partial task snapshot must not erase unrelated fields. Mask edits and retain existing pending-state reconciliation. Device presets are local preferences. There are no op schema changes, new dependencies or expected server image or memory costs.
