## Implementation

- [x] Route native watch writes through one background command and remove the debug seed receiver. Verify Android builds, the merged app manifests, and Wear runtime dependencies.
- [x] Apply allowlisted task and habit actions in the phone engine. Verify local ops, selective edits, dated writes, replay, and lock handling in web tests, then run `npm run build` and repository checks.
- [x] Verify a saved check-in requests a connected sync with no repeated watch action. Run the bridge tests and both Android module tests.
- [ ] Test edit, reopen, and check-in on the paired physical watch and phone before publishing.
