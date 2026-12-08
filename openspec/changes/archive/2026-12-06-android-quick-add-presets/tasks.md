# Tasks

- [x] Extend `mobile/contract/schema/widgets.json` with workspaces, labels and project `workspaceId`; run `make bridge-contract`
- [x] Publish workspaces, labels and project `workspaceId` in `web/src/lib/shellPublish.ts` and update fixtures & tests (`cd web && npm test`)
- [x] Extend `shellUrlAction` / `handleShellUrl` in `web/src/lib/shellActions.ts` and `web/src/app/QuickAddSheet.tsx` for preset workspace switching and removable prefill defaults (`cd web && npm test && npm run build`)
- [x] Add `QuickAddPreset.kt`, `QuickAddConfigActivity.kt` (`APPWIDGET_CONFIGURE` + `ACTION_CREATE_SHORTCUT`), `Prefs` persistence, resizable `QuickAddWidget` updates and manifest/string entries
- [x] Add unit tests (`QuickAddPresetTest.kt`) and verify `make android`, `make repo-check` and `make openspec-validate`
