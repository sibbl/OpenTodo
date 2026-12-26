## Decisions

1. Share the dated action, pending state and publication with the single Habit widget. Keep all habit operations in the phone's web engine.
2. On Android 12 and later, hand the bounded list and its count to the launcher together. On earlier versions, retain the remote views service. Locked publications expose no habit rows.

The widget uses the existing Android APIs and makes no network requests.
