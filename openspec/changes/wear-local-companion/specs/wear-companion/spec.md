## Purpose

Let a paired Wear OS watch display Today and capture or complete a task through the phone's authenticated, local-first OpenTodo engine.

## ADDED Requirements

### Requirement: Explicit, local pairing

The companion SHALL exchange data only with a phone explicitly paired to this watch and only over an authenticated local device connection. A disconnected device SHALL retain the association without sending data to an intermediary. Revocation SHALL invalidate that association before either device accepts its next message.

#### Scenario: An unknown device is nearby

- **WHEN** a watch or another phone requests data without completing mutual pairing
- **THEN** it receives no task, identity or account data and cannot submit an action

#### Scenario: The paired devices are apart

- **WHEN** both devices have internet access but the local connection is unavailable
- **THEN** the watch reports the phone as unavailable and no remote relay carries its snapshot or queue

### Requirement: A watch view respects the phone's privacy settings

The phone engine SHALL publish a bounded Today view. Titles require explicit consent and a live, unlocked session. Tiles and complications SHALL use the same policy. When the connection or session ends, all watch surfaces SHALL redact titles, including offline. Reconnection SHALL replace the watch view with the newest authorized projection.

#### Scenario: Lock the account or watch

- **WHEN** an encrypted account locks, the person signs out, the watch locks or the authenticated local connection expires
- **THEN** the watch hides titles on the list, tile and complication and discards the title-bearing snapshot

#### Scenario: Reconnect after changes elsewhere

- **WHEN** a paired and unlocked watch reconnects after tasks have changed
- **THEN** the phone's current authorized view replaces the stale counts and completion states

### Requirement: Watch actions become durable local operations

The watch SHALL retain each permitted capture or completion under a stable identifier until the phone engine commits or explicitly rejects it. The phone SHALL use the existing parser, task semantics, encryption and operation log. The engine SHALL be able to commit with its server offline and synchronize via its normal conflict rules after reconnecting.

#### Scenario: A local acknowledgement is lost

- **WHEN** a phone created a task or completed a recurring occurrence, lost the reply and receives the same action again
- **THEN** it acknowledges the original outcome and creates neither a second task nor another recurring occurrence

#### Scenario: Submit with no local connection

- **WHEN** a watch accepts an action while apart from its phone
- **THEN** it marks the action pending, retains it within the paired account's privacy policy and offers it to that account on reconnect

#### Scenario: The account or destination changed

- **WHEN** a pending action belongs to a revoked pairing, an earlier account, or a destination the user can no longer edit
- **THEN** the phone rejects it explicitly and the watch never applies it to a different account or destination
