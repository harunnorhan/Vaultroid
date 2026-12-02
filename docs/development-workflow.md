# Vaultroid development workflow

Vaultroid uses `develop` as the default integration branch and `main` for stable releases. The developer owns GitHub issue and pull request creation, code review, and final merge decisions. Codex can publish changes to an authorized task branch after the developer approves the reviewed changes. Repository engineering rules are in [AGENTS.md](../AGENTS.md).

## Current baseline and planned stack

The current repository contains a single Android application module using Kotlin, Jetpack Compose, and Material 3. Multi-module Clean Architecture, MVVM with unidirectional data flow, and the feature-level use of coroutines and Flow are planned. Hilt, Retrofit, OkHttp, Kotlinx Serialization, Room, DataStore, Paging 3, WorkManager, Android Keystore integration, BiometricPrompt, and GitHub Actions are also planned. The Demo and Sandbox variants are planned. Verify the repository state before relying on any of these integrations.

## From requirement to post-merge synchronization

1. **Draft the issue in ChatGPT.** Prepare the title and body with the problem, scope, acceptance criteria, architecture and security considerations, and validation plan.
2. **Create the GitHub issue manually.** The developer creates the issue and gives Codex its number and the authorized scope.
3. **Synchronize and branch.** Codex checks the working tree and staging area, stops for unexpected changes, and fetches and prunes `origin`. Verify that `develop` matches `origin/develop`. When authorized, fast-forward local `develop` if needed and create or switch to the assigned task branch from the synchronized base.
4. **Implement the authorized scope.** Codex follows `AGENTS.md`, preserves unrelated work, and adds meaningful tests for new application behavior.
5. **Validate and review locally.** Codex reviews the diff and new files, checks for sensitive information, and runs the applicable checks in the pre-commit quality gate.
6. **Deliver an implementation report.** Codex describes the changes, files, validation results, security and architecture considerations, limitations, and a suggested Conventional Commit. Leave the changes unstaged for developer review.
7. **Obtain developer approval.** The developer reviews the proposed changes. Explicit approval must identify the task and the reviewed changes and cover staging, committing, and pushing before Codex performs those actions.
8. **Publish the approved changes.** Codex stages only the reviewed task files, checks the staged diff against the approval, and creates a Conventional Commit. Codex verifies the outgoing commits and destination before pushing the authorized task branch. Material changes require revalidation, renewed review, and approval before publication.
9. **Draft the pull request in ChatGPT.** Prepare the title and body with the scope, validation, limitations, and `Closes #N` for the issue. Suggest a squash commit message when useful.
10. **Open the pull request manually.** The developer creates the pull request from the task branch into `develop`.
11. **Run configured CI.** When workflows are configured, GitHub Actions runs applicable pull request checks. Review actual results for the revision being merged. Report when checks have not run.
12. **Resolve failed checks.** Codex investigates the failure, makes a scoped correction, and reruns applicable local validation. Repeat review and approval before staging, committing, and pushing the correction. Verify the new CI result.
13. **Review and squash-merge manually.** The developer reviews the pull request and uses **Squash and merge** once applicable validation and required checks pass.
14. **Confirm issue closure.** GitHub closes the issue linked by `Closes #N` after merging into the default branch when automatic closing of linked issues is enabled. Check the resulting issue status.
15. **Confirm remote branch cleanup.** GitHub deletes the merged remote task branch when automatic deletion is enabled and repository rules permit deletion.
16. **Synchronize locally.** Codex follows the post-merge checks below, including verification that the task changes are present.

For stable releases, the developer reviews and merges a release pull request from `develop` into `main` after release validation.

See GitHub’s documentation for [linking pull requests to issues](https://docs.github.com/en/issues/tracking-your-work-with-issues/using-issues/linking-a-pull-request-to-an-issue), [automatic issue closing](https://docs.github.com/en/repositories/managing-your-repositorys-settings-and-features/managing-repository-settings/managing-auto-closing-issues), and [automatic branch deletion](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/configuring-pull-request-merges/managing-the-automatic-deletion-of-branches).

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

Carry the issue number through the branch name and pull request. Use `Refs: #123` as a commit footer for traceability and `Closes #123` in the pull request body to request issue closure on merge into the default branch.

## Conventional Commits

Use `type(scope): description` with an optional scope in parentheses. Choose the type based on the change, such as `feat`, `fix`, `docs`, `chore`, `refactor`, or `test`. Write a short imperative description. Use a body for context and footers for references or breaking changes where appropriate. Mark a breaking change with `!` before the colon or a `BREAKING CHANGE:` footer. See the [Conventional Commits 1.0.0 specification](https://www.conventionalcommits.org/en/v1.0.0/).

```text
feat(accounts): add account overview

Refs: #123
```

## Pre-commit quality gate and approval

- Verify the active task branch and compare the proposed changes with the authorized scope. Inspect both staged and unstaged changes and read untracked task files directly. Stop for unexpected changes.
- Check that the proposed changes contain no credentials, tokens, personal financial information, or other sensitive data. Use synthetic test data and redact diagnostics.
- Run Git diff validation and relevant build, lint, test, and security checks. Test new application behavior, including failure paths and edge cases. Report the commands and actual results, including why any checks were skipped or blocked. A failed or blocked required check stops publication.
- For the current `:app` baseline, example commands include `./gradlew :app:assembleDebug`, `./gradlew :app:lintDebug`, and `./gradlew :app:testDebugUnitTest`. Use `./gradlew :app:connectedDebugAndroidTest` when instrumentation is relevant and a device or emulator is available. Confirm task names as modules and variants evolve.
- For documentation-only changes, inspect the documents and links and run applicable Git checks. If Android builds or tests are skipped, explicitly justify the skip in the report.
- Obtain explicit approval identifying the task and the reviewed changes before staging, committing, or pushing. Follow any separate publication instruction required by the task. Check that the staged diff matches the approval before committing. Repeat validation and developer review and approval after any material change, including CI corrections.

## CI/CD and merge controls

- Keep automatic merging disabled. The developer makes the final merge decision. Once branch protection and required checks are configured, all required checks must pass before merging.
- Verify enabled workflows, repository protection, and required checks before describing them as active. A green mergeability indicator without executed CI checks does not establish successful validation. Record the checks that actually ran for the pull request revision. See [GitHub’s required status check guidance](https://docs.github.com/en/pull-requests/how-tos/merge-and-close-pull-requests/troubleshooting-required-status-checks).
- Investigate failed checks using the relevant logs and test output. Fix the cause within the task scope and revalidate. Do not bypass failures, override validation, or weaken or remove tests solely to make CI pass.
- Keep `develop` as the default integration branch and `main` as the stable release branch. Implementation commits and direct pushes to either branch are prohibited.

## Post-merge synchronization and cleanup

1. Check the working tree, staging area, and local commits. Preserve developer work and stop for unexpected changes.
2. Fetch and prune `origin`, switch to `develop`, and fast-forward it when authorized. Verify local `develop` matches `origin/develop` and check whether the remote task branch is gone.
3. Verify the actual task changes on updated `develop` by comparing relevant file contents or the expected diff. A squash merge creates a new commit, so verify the changes before considering local deletion.
4. If local branch removal is in scope, use ordinary `git branch -d` only. If Git refuses deletion, retain the branch and report the reason. Never force deletion.
