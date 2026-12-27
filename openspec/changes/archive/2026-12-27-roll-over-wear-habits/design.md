# Design

## Context

Watch tiles, complications and the Habits page draw a saved phone handover between updates.

## Goals / Non-Goals

Keep the displayed check and the action aligned through a day boundary, without adding a network request. No new UI or watch-side recurrence logic.

## Decisions

Use the engine’s inclusive cycle end and actual check-in date on fresh and cached publications. Recompute the logical date on display and tap. Ignore yesterday’s pending daily display after the boundary. Preserve the existing queue and the dates of unsent actions. Exclude avoidance habits from check-in controls.

## Risks / Trade-offs

Earlier publishers have no cycle fields. The watch can still expire yesterday’s daily checks. The OS controls when it asks for updated tile content. No material server, memory or bundle cost.
