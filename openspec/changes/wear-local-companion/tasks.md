## 1. Review the transport before implementation

- [ ] 1.1 Record the owner's decision on the relay, supported OS versions, privacy defaults and prototype acceptance measurements in the design.
- [ ] 1.2 Spike local pairing on a physical phone and watch. Record model/OS, permissions, the sign-out/re-pair flow, background latency and battery measurements. Repeat on a phone without Google Play services and with both internet connections blocked.
- [ ] 1.3 Verify that an unrelated application, a previously revoked peer and a device outside local range receive no data and cannot post actions. Present the results for review before committing to the transport.

## 2. Connect the phone engine and watch UI

- [ ] 2.1 Specify bounded protocol messages and offline receipts. Add shared fixtures for stale versions, replay after a lost reply, wrong-account messages and partial snapshots.
- [ ] 2.2 Route pilot actions through the phone's authenticated engine. Run the existing web tests and build with `npm test` and `npm run build` in web/. Test offline capture, concurrent edits, recurring completion, an encrypted lock and a process restart between mutation and receipt.
- [ ] 2.3 Implement Today, capture, completion, tile and complication behind the native-surfaces beta controls. Check the same projected counts and edit results on the watch, phone and a second client after reconnection.
- [ ] 2.4 Test device lock, phone disconnect, expired pairing and sign-out on each watch surface. Verify queued captures follow the approved retention policy and system-cached complications discard titles within the agreed limit.

## 3. Verify distribution and operation

- [ ] 3.1 Build the phone and watch packages from a clean checkout. Run the repository dependency checks, inspect both resolved dependency graphs and manifests, scan the full source with the F-Droid scanner, and record size changes.
- [ ] 3.2 Record device checks on the supported hardware with internet disabled and inspect network traffic during pairing, syncing and reconnecting. Confirm that only the configured OpenTodo server receives network sync and that a disconnected watch queues its action locally.
