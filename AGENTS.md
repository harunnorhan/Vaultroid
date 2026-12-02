# Vaultroid engineering instructions

These instructions apply throughout the repository. Vaultroid is an Android digital banking portfolio application for simulated and sandbox operations. It does not process real money. The project currently has one application module with Kotlin, Jetpack Compose, and Material 3. Treat the remaining target architecture and technologies as planned until the repository contains them. See the [development workflow](docs/development-workflow.md) for task ownership and handoff.

## Architecture

- Follow multi-module Clean Architecture as features are introduced. Keep domain logic independent of Android, Compose, networking, and persistence. Presentation uses domain contracts, data implements them, and the app composes the implementations.
- Define repository contracts at the domain boundary and keep implementations in the data layer. Keep network DTOs, persistence entities, domain models, and UI models separate. Map between them at their boundaries.
- Use MVVM with unidirectional data flow. Composables send user actions to the ViewModel, which coordinates work and exposes immutable UI state for rendering.
- Favor constructor injection and depend on contracts at meaningful boundaries. Apply SOLID principles with focused responsibilities and introduce abstractions when they serve a concrete need.

## Kotlin and Compose

- Write idiomatic Kotlin with clear types and nullability. Keep mutable state private and expose read-only state to consumers.
- Use structured concurrency. Give coroutine work an explicit owner and scope, such as `viewModelScope` for screen work. Preserve cancellation when handling failures.
- Collect UI-facing flows with lifecycle awareness in Compose, for example with `collectAsStateWithLifecycle` where available.
- Hoist state to the appropriate owner. Prefer stateless, reusable composables with state and event callbacks where practical. Keep business rules out of composables.
- Preserve accessibility semantics, meaningful labels, focus order, and scalable text. Make layouts adapt to different screen sizes and window configurations.

## Fintech security and correctness

- Keep privileged secrets out of the APK, source, and fixtures. Never access or expose authentication secrets or disclose credentials, access tokens, refresh tokens, passwords, or personal financial information.
- Use synthetic test data. Redact sensitive values from logs, diagnostics, and shared output. Review storage, cloud backup and device transfer, session expiry, and logout cleanup before handling sensitive data.
- Represent monetary amounts with exact decimal or integer minor units. Define currency and rounding explicitly, including where rounding occurs.
- Account for duplicate submissions, retry safety, and idempotency. Verify the result of an ambiguous operation before attempting it again. Never execute real financial operations.

## Environment isolation

- Keep Demo isolated with simulated banking operations and synthetic data. Demo must never call sandbox services.
- Use explicitly configured Open Bank Project sandbox services for Sandbox. Surface configuration or connectivity failures in Sandbox. Never silently fall back to Demo.
- Do not mutate shared public sandbox accounts. Verify authentication capabilities and API permissions for the intended operation before relying on them.

## Build configuration

- Use the committed Gradle Wrapper and centralize dependency versions in the version catalog. Update versions only within an authorized task.
- Preserve AGP built-in Kotlin. Add the legacy Android Kotlin plugin only for a verified requirement within an authorized task.
- Maintain configuration cache compatibility where practical. Distinguish the JVM that runs the Gradle daemon from the Java and Kotlin bytecode targets.

## Testing

- Add meaningful tests for new behavior across success, failure, and edge cases. Cover ViewModel state transitions, repository behavior, and monetary calculations and validation when they are affected.
- Run relevant build, lint, and test tasks when the task permits them. Report the actual results. Identify skipped or blocked checks and never report an unexecuted check as passed.

## Git and GitHub

- Codex may inspect local status, history, and diffs, implement scoped changes, create, edit, or delete authorized files, run relevant validation, and suggest commit messages and pull request descriptions.
- Create or switch local task branches only when explicitly authorized. Check the branch and working tree before editing. Never modify unrelated developer changes or edit directly on `main` or `develop`.
- Never stage files, including with `git add`. Never create or amend commits, push branches or tags, merge, rebase, run hard resets, or perform destructive cleanup.
- Never create, edit, close, or delete GitHub issues or create or merge pull requests. The developer performs all staging, commit, push, issue, pull request, and merge operations manually.

## Task completion

End every implementation task with a report covering:

- The implemented changes and an inventory of created, modified, and deleted files.
- Architecture and security considerations.
- Validation commands and actual results, including checks that were skipped or blocked.
- Known limitations, unresolved issues, and assumptions, clearly distinguished from verified results.
- A suggested Conventional Commit message.

Stop after delivering the report and leave all task changes unstaged.
