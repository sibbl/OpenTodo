## Why

Android shortcut capture can show the backdrop before the input, lose a project preset during startup, or leave the panel visible after a successful add.

## What Changes

Show the sheet and backdrop together and return to the launcher as soon as the web engine acknowledges a local save. Preserve the target project on shortcut launches.

## Impact

Android Quick Add shortcuts in the native-shells capability and the web quick-add sheet. No new dependencies, permissions, or data fields.

This fixes the existing Android Quick Add overlay. It adds no roadmap item. The in-app sheet layout and the sync protocol are out of scope.
