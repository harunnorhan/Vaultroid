# Vaultroid engineering instructions

These instructions apply throughout the repository. Read the [engineering direction](docs/engineering-direction.md) and [development workflow](docs/development-workflow.md) at the start of every Vaultroid conversation and before every technical planning or implementation task. The engineering direction is the authoritative strategic decision record. Resolve conflicts with the developer. Changing the strategy, architecture direction, milestone order or acceptance criteria requires explicit developer approval.

When resuming work, verify the branch, baseline, working tree, index, local commits, current issue, PR, CI results for the relevant revision and unresolved blockers. Report unavailable evidence. Follow the [mandatory sequence](docs/engineering-direction.md#mandatory-sequence-after-issue-51) before proposing new features. Never infer product completion from closed issue counts.

## Current implementation

Vaultroid is an Android banking portfolio application. It handles no real money. The implemented banking experience is an offline Demo. Real Open Bank Project (OBP) Sandbox integration is mandatory for the primary product and remains unimplemented.

- `:app` owns startup, onboarding persistence, Hilt bindings, typed navigation hosts and the adaptive shell. `:feature:onboarding` owns the introduction. `:feature:auth` owns Sign In, Unlock and the activity-scoped, in-memory Demo session.
- `:feature:home`, `:feature:accounts`, `:feature:transactions`, `:feature:transfer` and `:feature:cards` present the Demo banking flows.
- `:core:domain` defines authentication and banking contracts, models and validation. `:core:data` implements Demo authentication. Both are Kotlin/JVM modules. `:core:database` implements Room-backed Demo banking storage and operations.
- `:core:financialui` provides shared financial presentation and session access contracts. `:core:designsystem` owns the dark Material 3 theme, design tokens, typography, assets and reusable components. See the [design system guide](docs/design-system.md).

Treat additional modules, technologies and integrations as planned until verified in the repository.

## Backend integration requirements

- Before backend-dependent implementation, verify actual endpoint contracts, authentication, authorization and current permissions for the intended operation. Follow the [backend evidence requirements](docs/development-workflow.md#backend-evidence). Historical grants and API Explorer results cannot establish current app capabilities.
- Require real registration, authentication, profile and owned-account retrieval. Test provisioning cannot satisfy registration. Obtain an explicit developer decision for any registration limitation or unsupported capability, including card and payment operations.
- In Sandbox, the backend owns balances, transactions and operation results. Use Room only as a scoped offline read cache. Enforce provider, user and session isolation, including concurrent work, stale responses and logout. Never execute Sandbox financial operations locally.
- Require server-side authorization and reconciliation of financial writes. Verify status, balances and history against server records. Do not claim integration without redacted end-to-end Sandbox evidence.
- Ensure every visible action and navigation path works. Omit unsupported controls and never fabricate financial success or provider capabilities.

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

- Never request credentials in chat or include secrets in logs, recordings, CI artifacts or review evidence.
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

## Mandatory planning gate

- Every implementation task starts with read-only technical planning. Planning must not modify files, create or switch branches, or execute implementation changes.
- The technical plan must identify the repository baseline and findings, requirements and scope, architecture or process impact, affected files, implementation sequence, security and performance considerations, required and optional validation, device testing strategy, acceptance criteria mapping, proposed logical commit groups, and risks, assumptions, and limitations.
- Wait for explicit developer approval of the plan and a separate implementation instruction before implementing. Material deviations require renewed approval before proceeding. CI corrections also require a correction plan and developer approval before modifying files.

## Git and GitHub

- Codex may inspect repository files, status, history, and diffs and prepare technical plans. During authorized implementation, Codex may create or switch explicitly authorized task branches, modify approved files, run applicable builds, lint, tests, and security checks, perform applicable emulator or device validation, and inspect CI results.
- Codex may recommend logical commit groups, Conventional Commit messages, and exact Git commands for the developer to execute manually. These recommendations do not authorize Codex to execute publication commands.
- Staging, creating or amending commits, and pushing branches or tags are exclusively developer-managed. Codex must never perform these operations, even after approval. These restrictions also apply to CI corrections.
- The developer owns GitHub issue creation, pull request creation, code review, and final merge decisions. Codex must never create, modify, close, or delete GitHub issues, or create, approve, or merge pull requests. Keep automatic merging disabled.
- Check the branch, working tree, staging area, and local commits before editing. Fetch and prune before branching when authorized. Stop for unexpected changes and preserve unrelated developer work. Implementation commits and direct pushes to `main` or `develop` remain prohibited.
- Codex may perform authorized non-destructive post-merge synchronization, including fetching and pruning stale remote-tracking refs and fast-forwarding local integration branches. Follow the development workflow to preserve ignored files, stop on divergence, and verify integrated content before any authorized ordinary branch deletion. Retain branches when normal deletion is refused.
- Never force-push, force-delete branches, rebase, hard-reset, or perform destructive cleanup. Never access or expose authentication secrets or modify unrelated developer work.

## Validation and review gate

- During planning, classify each check as a required local check, required PR check, optional check, or not applicable. Report results as `PASSED`, `FAILED`, `BLOCKED`, `SKIPPED`, `NOT RUN`, or `NOT APPLICABLE`, with actual execution evidence for every passed check.
- A failed, blocked, or unexecuted required local check prevents publication. A failed, blocked, pending, or unexecuted required PR check prevents merging. PR-only checks need not complete before the initial push. Do not silently downgrade required validation when infrastructure is unavailable; changes to required validation need explicit review and developer approval.
- Verify the authorized task branch and file scope, inspect diffs and task files for sensitive information, and run applicable Git diff checks. Stop for unexpected staged or unstaged changes. Document reasons for omitted optional or non-applicable checks.
- Select proportional build, lint, unit, integration, instrumentation, Compose UI, regression, accessibility, adaptive layout, security, and performance checks using the development workflow. Distinguish desired device coverage from verified infrastructure. Documentation-only tasks do not require irrelevant Android checks; record their non-applicability explicitly.
- Never override failed validation or weaken or remove tests solely to obtain a successful result. Verify configured CI and branch protections before describing them as active; a green mergeability indicator alone does not prove checks executed. Revalidate material changes and obtain renewed review and approval, including CI corrections.

## Implementation handoff

Leave all task changes unstaged for ChatGPT and developer review. The developer manually stages, commits, and pushes reviewed changes; implementation approval never grants Codex publication authority.

Deliver an implementation report containing:

- Implementation summary, architectural and implementation decisions, and a complete changed-file inventory.
- A reviewable Git diff or patch and acceptance criteria verification.
- Executed validation commands and actual results, with applicable multi-device evidence and reasons for skipped, blocked, or non-applicable checks.
- Security and performance considerations, known limitations, and deviations from the approved plan; distinguish verified findings from assumptions.
- Proposed logical commit groups with exact file paths and Conventional Commit messages, and the final Git status.

Follow the [development workflow](docs/development-workflow.md) for the complete planning and implementation report formats, developer-managed publication, CI corrections, and safe post-merge synchronization.
