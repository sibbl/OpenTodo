## Decisions

Use the existing web sheet and its local-first write path. Signal completion after the write succeeds so dismissal can start before React paints the accessible status. Older bundles can continue to acknowledge a save through that status. The Android host controls first-frame presentation without changing the in-app sheet.

The web router owns project and workspace defaults. A compatibility launch must preserve the project ID and original draft. There are no op-schema or interface-budget changes.

## First-frame verification

The first positioned frame was captured from the running web app in light and dark themes. The checkerboard shows WebView transparency.

- [Phone sheet at 390 px](quick-add-first-frame-390.png)
- [Popover at 1280 px](quick-add-first-frame-1280.png)
