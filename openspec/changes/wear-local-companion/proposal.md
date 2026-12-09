## Why

The Native surfaces roadmap calls for Today, completion, quick capture, a tile and a complication on Wear OS. The reference PR sends task snapshots over the Wearable Data Layer and applies some edits through REST using a phone session cookie. Its reviewer requested a design using the configured server directly or a local phone connection. [Review on #2646](https://github.com/OpenTodoApp/OpenTodo/pull/2646#issuecomment-7493614396)

## What Changes

- Prototype a user-paired, local Bluetooth connection between the watch and the OpenTodo phone app. The phone's existing signed-in web engine supplies Today and handles capture and completion.
- The watch may queue an action while its phone is unreachable. The phone acknowledges a local operation once, including while its server is offline. E2EE secrets stay in the phone engine.
- Build both Android packages from the same source tree using platform and compatible AndroidX dependencies. Verify the source and build with F-Droid's scanner before publication.
- The first release covers Today, text capture and completion. Tiles and complications show the published view. Voice input, habit edits, arbitrary project editing, independent server login and remote relay are outside this first milestone. Voice can be discussed once local dictation is available.

## Capabilities

### New Capabilities

- `wear-companion` covers explicit pairing, redacted local views and durable capture and completion through the phone's operation log.

## Impact

Advances the `wear-companion` row in ROADMAP.md and revisits the transport choice left open by the native-surfaces umbrella. The protocol is a local watch/phone interface. Server routes, the op schema, environment variables and existing phone workflows stay compatible. The design and device experiment require maintainer review before implementation.
