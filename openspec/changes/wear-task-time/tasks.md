## 1. Composer and schedule

- [x] 1.1 Confirm the layout using the two Proposals/wear-task-time previews.
- [ ] 1.2 Implement preset selection, preset editing, custom time, Back and clearing. Verify Add and Edit in English and German with the native watch clock format.
- [x] 1.3 Carry the time through creation and selective edits. Verify midnight, date changes, clearing and unchanged fields with Wear unit tests.

## 2. Verification

- [x] 2.1 Verify the phone Quick Add parser, edit mask, replay and queue with targeted tests. Run npm test and npm run build in web/ for any frontend changes.
- [x] 2.2 Build and test both Android modules and verify the debug signatures.
- [ ] 2.3 Verify a paired watch and phone can reopen a scheduled task after refresh. Validate the OpenSpec change and run make check before closing it.
- [x] 2.4 Verify flexible day parts on creation, switching to a specific time, snapshots and replay with engine and Wear tests.
