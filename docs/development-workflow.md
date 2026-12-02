# Vaultroid development workflow

Vaultroid uses `develop` for integration and `main` for stable releases. Use local task branches for implementation and open routine pull requests into `develop`. The developer handles staging, commits, pushes, and all GitHub issue and pull request operations. Repository engineering rules are in [AGENTS.md](../AGENTS.md).

## Current baseline and planned stack

The current repository contains a single Android application module using Kotlin, Jetpack Compose, and Material 3. Multi-module Clean Architecture, MVVM with unidirectional data flow, and the feature-level use of coroutines and Flow are planned. Hilt, Retrofit, OkHttp, Kotlinx Serialization, Room, DataStore, Paging 3, WorkManager, Android Keystore integration, BiometricPrompt, and GitHub Actions are also planned. The Demo and Sandbox variants are planned. Verify the repository state before relying on any of these integrations.

## From requirement to release

1. **Plan in ChatGPT.** The developer uses ChatGPT to define the problem, acceptance criteria, in-scope changes, architecture boundaries, environment behavior, security implications, and validation. Record open decisions and verify assumptions before implementation depends on them.
2. **Create the GitHub issue manually.** The developer records the agreed scope, acceptance criteria, and testing expectations in an issue. Give Codex the issue number and agreed task details without including credentials or financial data.
3. **Authorize a local task branch.** The developer provides the desired branch name and explicitly authorizes creation or switching when needed. Codex checks the current branch and working tree first. Create a local branch from the agreed `develop` ref or use the assigned task branch if it is already checked out. Pause if the branch or unrelated changes conflict with the task.
4. **Implement the agreed scope.** Codex follows `AGENTS.md`, keeps the change focused, and adds behavior tests where appropriate. Record implementation choices and any assumptions that affect the result.
5. **Run validation.** Codex runs the relevant build, lint, and test tasks with the committed Gradle Wrapper when permitted. Choose tasks for the changed module and configured variants. Record the commands, actual results, and any skipped checks.
6. **Review the change.** Codex inspects the diff and reads new unstaged files directly. The developer reviews the implementation against the issue, including test coverage and any architecture or security impact. Codex provides an implementation report and suggests a commit message and, if useful, a pull request description.
7. **Stage and commit manually.** The developer stages only task files, reviews the staged diff, and creates a Conventional Commit. Task changes remain unstaged at the Codex handoff.
8. **Push manually.** The developer pushes the task branch to the repository.
9. **Open the pull request manually.** The developer targets `develop`, references the issue, and records the changes, validation, and known limitations.
10. **Merge and close the issue manually.** After review and applicable checks pass, the developer merges the pull request into `develop`, confirms the acceptance criteria, and closes the linked issue.
11. **Promote a stable release.** The developer opens and merges a release pull request from `develop` into `main` after release validation.

## Branch naming and issue traceability

Use lowercase prefixes and hyphen-separated names. When the task has an issue, use the format `<prefix>/<issue-number>-<short-description>`, for example `feature/123-account-overview`. Use the assigned name for existing branches, such as `chore/project-setup`.

| Prefix | Use |
| --- | --- |
| `feature/` | New functionality |
| `fix/` | Routine defect correction |
| `chore/` | Repository setup, tooling, or housekeeping |
| `refactor/` | Restructuring that preserves behavior |
| `docs/` | Documentation work |
| `test/` | Changes focused on test coverage or fixtures |
| `hotfix/` | Urgent correction for a stable release. Agree on the base and integration path before branching. |

Carry the issue number through the branch name and pull request, and optionally through a commit footer. Reference the issue as `Refs #123` in the pull request description so the developer can close it manually after checking the outcome.

## Conventional Commits

Use `type(scope): description` with an optional scope in parentheses. Choose the type based on the change, such as `feat`, `fix`, `docs`, `chore`, `refactor`, or `test`. Write a short imperative description. Use a body for context and footers for references or breaking changes where appropriate. Mark a breaking change with `!` before the colon or a `BREAKING CHANGE:` footer. See the [Conventional Commits 1.0.0 specification](https://www.conventionalcommits.org/en/v1.0.0/).

```text
feat(accounts): add account overview

Refs: #123
```

## Validation and handoff

For the current `:app` baseline, examples include `./gradlew :app:assembleDebug`, `./gradlew :app:lintDebug`, and `./gradlew :app:testDebugUnitTest`. Use `./gradlew :app:connectedDebugAndroidTest` when instrumentation is relevant and a device or emulator is available. Confirm task names as modules and build variants evolve.

For documentation-only work, use the checks specified by the task. Inspect untracked documents directly because ordinary `git diff` omits them. Record actual validation and any limitations in the implementation report before handing the unstaged changes back to the developer.
