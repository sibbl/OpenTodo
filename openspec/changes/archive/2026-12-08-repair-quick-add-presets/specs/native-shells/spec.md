## ADDED Requirements

### Requirement: Preserve preset destinations

Editing unrelated fields SHALL preserve stored workspace, project and label identifiers even when the publication is locked or incomplete. The sheet SHALL allow choosing a different destination workspace.

#### Scenario: Launch a project preset from the home screen

- **WHEN** a cold launch opens `/?add=Milk&project=<id>` with a different default start view
- **THEN** Quick add displays the draft and the selected project together and waits for submission

#### Scenario: Rename a locked preset

- **WHEN** only the preset name is edited while its workspace is unavailable
- **THEN** saving preserves the destination and labels
