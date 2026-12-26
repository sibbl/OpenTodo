## 1. Local build

- [x] 1.1 Test projection, native pass-through and privacy guards with `cd web && npx vitest run scripts/combined-habits.test.mjs`.
- [x] 1.2 Verify dated actions against a disposable stock 1.24 server, including overdue habits, tiny check-ins, amounts, retries and watch actions.
- [x] 1.3 Build both combined debug APKs and run the phone and watch unit tests with Gradle.
- [ ] 1.4 Verify a real launcher tap and its synced result with a test habit on a paired phone and watch.

## 2. Concurrent refresh and reminder completion

- [x] 2.1 Verify interruption, privacy and offline Done with the combined adapter tests and a released server.
- [x] 2.2 Verify dated notification withdrawal, reconnect and in-place upgrades on separate Android and Wear OS emulators.
