## Design

Apply the Android-provided date and time formats only when drawing the watch UI. The bridge's ISO calendar date and wall-clock time do not express instants. Format them in a fixed offset so a time-zone change cannot show a different day or hour. A missing or malformed value is not a label; keep the existing overdue fallback. No task rules or data writes change.

Use the short date to preserve the existing one-line row. The picker still retains and saves the original ISO token. Formatting remains available offline and different devices can display the same saved value in their own formats.
