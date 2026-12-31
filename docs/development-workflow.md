# Vaultroid development workflow

Vaultroid uses `develop` as the default integration branch and `main` for stable releases. The developer owns staging, commits, pushes, GitHub issue and pull request creation, code review, and final merge decisions. Codex plans, implements, and validates within the approved scope. See the [repository engineering instructions](../AGENTS.md).

Read the [engineering direction](engineering-direction.md), [AGENTS.md](../AGENTS.md) and this workflow at the start of each Vaultroid conversation and before every planning or implementation task. On resumption, verify the repository state and baseline, issue, PR, CI results for the relevant revision and outstanding blockers. Record unavailable evidence and resolve conflicts with the developer. Strategic changes require explicit developer approval.

Follow the [mandatory milestone order](engineering-direction.md#mandatory-sequence-after-issue-51). The architecture audit comes first after Issue #51. Defer Payments and unrelated features. Report progress by demonstrated user flows, evidence, limitations and pending decisions. Never calculate product completion percentages from closed issue counts.

## Current baseline and planned stack

The [Gradle settings](../settings.gradle.kts) declare eleven Android modules and two Kotlin/JVM modules. The separate `build-logic` included build supplies Android conventions. See the [module inventory](../README.md#modules), [version catalog](../gradle/libs.versions.toml) and [design system guide](design-system.md).

| Implemented area | Modules and responsibilities |
| --- | --- |
| Application | `:app` owns startup, onboarding storage, Hilt bindings, separate typed navigation hosts and the adaptive shell. |
| Entry and access | `:feature:onboarding` renders the introduction. `:feature:auth` handles Sign In, Unlock and the Demo session. |
| Banking | `:feature:home`, `:feature:accounts`, `:feature:transactions`, `:feature:transfer` and `:feature:cards` present local Demo data and actions. |
| Android libraries | `:core:designsystem` supplies the Material 3 theme, Inter typography, assets and components. `:core:financialui` shares financial presentation and session access contracts. `:core:database` uses Room for synthetic accounts, history, atomic transfers, receipts, card status and scoped reset. |
| Kotlin/JVM libraries | `:core:domain` defines authentication and banking models, contracts and validation. `:core:data` implements stateless Demo authentication and supplies the sign-in fixture. |

The app uses Core SplashScreen 1.2.0, Navigation Compose 2.9.8 and Kotlinx Serialization Core 1.7.3. KSP 2.3.16 generates code for Hilt 2.61 in the app and authentication feature and for Room 2.8.5 in the database module. The catalog pins Coroutines 1.9.0. CI runs Gradle on JDK 25. The modules use Java 11 compatibility, and the Kotlin/JVM modules explicitly target JVM 11 bytecode.

### Local Demo behavior

Startup uses Preferences DataStore 1.3.0 to resolve onboarding before first draw. The completion flag lives in a dedicated file excluded from backup and device transfer. The app waits for a durable write before replacing the onboarding root. A read failure or five-second timeout offers a retry, a write failure keeps the current page, and confirmed corruption replays onboarding. Completing onboarding never grants access.

The app binds the local authentication repository through Hilt. When the user chooses **Use demo details**, an app callback supplies the sample from `DemoAuthFixture`. The authentication feature depends on domain and the design system, with no dependency on data or onboarding.

The activity-scoped `SignInViewModel` creates an in-memory session only after the repository accepts the submitted details. The earlier of five minutes without interaction and 30 seconds after a genuine activity stop locks the session. Configuration changes retain the session and deadlines. The host checks elapsed realtime before allowing access on return.

Locking drops the protected stack and retains only the expected Demo identity and lock reason. Unlock requires a matching repository result. Each grant starts a new protected Home stack. Logout, process death or a permanent activity finish ends the session. Keep raw inputs out of saved state, logs, test reports and recordings. Check process death separately from activity recreation.

### Planned integration

Real OBP Sandbox integration is mandatory and remains unimplemented. The current build declares no `:core:network`, Retrofit, OkHttp or Demo/Sandbox product flavors. Existing serialization support does not supply an HTTP client or OBP payload integration. Room currently stores the Demo ledger. In Sandbox it may only cache server reads within the authorized scope.

Separate `:core:model` and shared DataStore modules remain deferred. Network libraries, payload serialization, Paging 3, WorkManager, Keystore integration, BiometricPrompt and persistent sessions require an assessed need and an approved plan before adoption.

### Local and hosted checks

The [root qualityCheck task](../build.gradle.kts) runs `assembleDebug`, `lintDebug` and `testDebugUnitTest` for all eleven Android modules, plus `:core:domain:build` and `:core:data:build` with their JVM tests.

[Android CI](../.github/workflows/android-ci.yml) runs on PRs targeting `develop` or `main` and pushes to either branch. A task-branch push alone does not trigger it. The required `Android Quality Gate` job checks the changed paths. For a confirmed nonempty diff containing only Markdown in the repository root or under `docs/`, the job skips Wrapper validation and Gradle execution. Review links and content locally. Mixed or unconfirmed changes run Wrapper validation and `./gradlew :qualityCheck`. Verify the actual job result and path classification on the PR revision before merge.

Run [Android Release and Instrumentation](../.github/workflows/android-verification.yml) manually when the approved validation plan calls for it. Its release job explicitly assembles, lints and unit-tests `:app`, `:core:designsystem`, `:feature:auth` and `:feature:onboarding`, builds both JVM modules and verifies the unsigned app APK and R8 mapping. Its separate API 37 emulator job runs `./gradlew :app:connectedDebugAndroidTest` and checks for results and skipped tests. Use the [local commands](../README.md#build-and-test) for the remaining release checks and database instrumentation.

### KSP incremental builds

With AGP built-in Kotlin, KSP 2.3.15 included its own generated classes directory on its incremental classpath. After an auth library edit, the previously absent directory appeared empty. On the next unchanged build, Gradle produced one extra classpath structure record and app KSP failed with `Number of loaded files in snapshots differs.` ([Issue #31](https://github.com/harunnorhan/Vaultroid/issues/31)).

[KSP 2.3.16](https://github.com/google/ksp/releases/tag/2.3.16) excludes that output from KSP's library inputs ([#3329](https://github.com/google/ksp/pull/3329)). Separately, when the saved and current snapshot file counts differ, KSP falls back to a full rebuild ([#3348](https://github.com/google/ksp/pull/3348)). Keep incremental processing enabled. The first build after the upgrade can reprocess sources because the plugin classpath changed.

All 57 controlled candidate builds passed, including 10 edit-and-repeat cycles and 26 unchanged repeats. The evaluation verified exclusion and recovery independently. Incremental and clean Hilt outputs differed in duplicate intermediate files and an unused parameter name, but the packaged instructions matched. This covers the reproduced failure on the pinned toolchain. Recheck incremental builds and Hilt generation when upgrading AGP, Kotlin, KSP or Hilt.

## From requirement to post-merge synchronization

1. **Draft the issue in ChatGPT.** Prepare the title, body, scope, and acceptance criteria.
2. **Create the issue manually.** The developer creates the GitHub issue.
3. **Prepare the planning prompt.** ChatGPT gives Codex the issue, baseline, scope, and read-only constraints.
4. **Deliver a technical plan.** Codex inspects the repository without changing files or creating branches and returns a planning report.
5. **Review and approve the plan.** ChatGPT and the developer review the plan. The developer explicitly approves it.
6. **Prepare a separate implementation prompt.** ChatGPT identifies the approved scope, files, task branch, baseline, validation, and stop conditions.
7. **Create the task branch and implement.** With explicit authorization, Codex checks the working tree, index, and local commits, fetches and prunes `origin`, and verifies that `develop` matches the expected `origin/develop` baseline. Stop if the state is unexpected. Create the authorized branch from that base and implement the approved plan.
8. **Validate locally.** Codex runs applicable builds, lint, tests, security checks, and device validation from the approved plan.
9. **Deliver an implementation report.** Codex provides actual results and a reviewable diff. Leave all task changes unstaged.
10. **Review the implementation.** ChatGPT and the developer check the diff against the approved scope and acceptance criteria.
11. **Prepare developer Git commands.** ChatGPT proposes logical commit groups, exact file paths and Git commands, and Conventional Commit messages.
12. **Stage and commit manually.** The developer stages the reviewed files, verifies the staged diff, and commits each approved group.
13. **Push manually.** The developer verifies the outgoing commits and destination, then pushes only the authorized task branch.
14. **Draft the PR in ChatGPT.** Prepare the title and body with scope, validation, limitations, and `Closes #N` when the PR completes the issue.
15. **Create the PR manually.** The developer opens the PR targeting `develop`. A successful push alone does not create a pull request.
16. **Run configured CI.** GitHub Actions runs applicable configured checks. Record the actual results for the relevant PR revision.
17. **Correct CI failures.** Codex investigates the evidence, prepares a correction plan, obtains developer approval before editing, and implements and revalidates the scoped correction. Provide a new unstaged diff.
18. **Publish the correction manually.** The developer reviews, stages, commits, and pushes the approved correction, then verifies CI on the updated PR revision.
19. **Draft the squash merge message.** After successful validation, ChatGPT prepares the title and description.
20. **Squash and merge manually.** The developer makes the final merge decision once required checks have passed.
21. **Confirm GitHub cleanup.** GitHub closes the linked issue on merge into the default branch when automatic issue closing is enabled. GitHub deletes the remote task branch when automatic deletion is enabled and repository rules permit it.
22. **Synchronize locally.** Codex performs the authorized post-merge checks and safe cleanup below.

A material change to the approved plan, including changes to required validation, requires renewed developer approval. For stable releases, the developer reviews and merges a release pull request from `develop` into `main` after release validation.

See GitHub's guidance on [issue linking](https://docs.github.com/en/issues/tracking-your-work-with-issues/using-issues/linking-a-pull-request-to-an-issue), [automatic issue closing](https://docs.github.com/en/repositories/managing-your-repositorys-settings-and-features/managing-repository-settings/managing-auto-closing-issues), and [automatic branch deletion](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/configuring-pull-request-merges/managing-the-automatic-deletion-of-branches).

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

## Developer-managed publication

After reviewing the unstaged implementation and its validation, the developer checks the active task branch and confirms there are no unexpected changes. ChatGPT supplies exact paths and commands for each independently reviewable commit group. Stage only the listed paths and inspect the whole staged diff before committing. Avoid broad staging commands. Review all outgoing commits and the destination before pushing. Implementation commits and direct pushes to `main` or `develop` are prohibited.

For example, once issue #7's two-document change is approved for publication, the developer runs each group below manually and reviews its results before continuing.

```bash
git status --short --branch
git add -- AGENTS.md docs/development-workflow.md
git diff --cached --check
git --no-pager diff --cached

git commit -m "docs: establish plan-driven development workflow" -m "Refs: #7"
git log --oneline origin/develop..HEAD

git push --set-upstream origin HEAD:refs/heads/chore/7-plan-driven-workflow
```

## Validation and quality gates

Classify each check in the approved plan as **required local**, **required PR**, **optional**, or **not applicable**. Record the command or procedure, actual outcome, and supporting evidence. Explain omissions and unavailable infrastructure.

| Result | Meaning |
| --- | --- |
| `PASSED` | The check ran and the recorded evidence meets the acceptance criteria. |
| `FAILED` | The check ran and did not meet an acceptance criterion. |
| `BLOCKED` | A missing prerequisite prevented execution or a conclusive result. |
| `SKIPPED` | An optional check was deliberately omitted. Record the reason. |
| `NOT RUN` | The planned check has no execution result yet, including a pending PR check. |
| `NOT APPLICABLE` | The check does not apply to the change. Record why. |

A failed, blocked, or unexecuted required local check prevents publication. Required PR checks run after the initial push and must pass before merging. Failed, blocked, pending, or unexecuted required PR checks prevent merging. Missing infrastructure does not change a check's classification. The developer must review and explicitly approve any change to required validation.

### Backend evidence

Before planning a backend-dependent implementation, identify the current evidence and gaps for each operation. Before implementation, verify the actual Sandbox contract, authentication and permissions. If evidence is missing, report the blocker and scope an authorized verification task. Preserve [historical observations](obp-sandbox-bank-validation.md) separately from current findings.

Record the date, environment, API version, method, path template, request and response contract, identity scope, required grants, observed HTTP status and server result. Redact sensitive values. Never request credentials in chat or copy secrets or personal financial data into evidence. Use dedicated authorized test resources and preserve shared accounts.

| Evidence | What it can establish | Limits |
| --- | --- | --- |
| Local Demo | Offline behavior, Room persistence, session boundaries and simulated financial invariants with synthetic data | Cannot establish any provider capability |
| Mocked API | Client mapping, error handling, authorization failures, cancellation and ambiguous responses against controlled examples | Cannot prove live permissions, server behavior or settlement |
| Live Sandbox | Actual contract and permission results for the tested operation, identity and date | Standalone HTTP or API Explorer checks cannot establish an Android integration |

For integration acceptance, demonstrate the [end-to-end Android journey](engineering-direction.md#release-evidence) against the real Sandbox. Verify registration separately from any authorized test provisioning. For writes, capture redacted authorization, operation status and reconciliation against server balances and history. Check ambiguous results before any retry. Report unsupported operations and obtain explicit developer approval for any change to requirements.

Include the applicable evidence types, blockers and decisions in the plan and implementation report. Select checks in proportion to the change. Classify local and hosted checks independently. A green CI run cannot substitute for live integration evidence.

### Select checks for the change

| Area | Planned validation |
| --- | --- |
| Documentation | Review exact scope, full diff including untracked content, Markdown structure, links and anchors, repository facts, strategic requirements, role consistency, sensitive information and whitespace. Android builds, lint, tests and device checks are inapplicable to documentation-only changes. The hosted PR gate still applies. |
| Debug and release builds, lint | Assemble and lint affected variants. Run `./gradlew :qualityCheck` for the daily debug checks across the Android modules. Include release checks when changing packaging, optimization, manifests, dependencies, build configuration, or release behavior. |
| Unit, integration, and regression tests | Cover affected logic and failure paths, including money precision, retries, and idempotency where relevant. Exercise repository, persistence, and API boundaries with synthetic data. Reproduce and test the original path for regressions. Example unit task: `./gradlew :app:testDebugUnitTest`. |
| Instrumentation and Compose UI | Exercise affected platform interactions, navigation, input, and state restoration on verified devices or emulators. Example: `./gradlew :app:connectedDebugAndroidTest`. |
| Startup | Verify a cold launch that starts the process, a warm launch that recreates the activity in a retained process, and a hot resume that retains the activity. Compare first-draw timing on the same device and build type before and after the change, and review the handoff in device light mode. |
| Accessibility and adaptive layouts | Check semantics, focus, contrast, touch targets, large text, and relevant assistive technology. Verify resize, rotation, and fold transitions and state retention on the applicable configurations. |
| Security and performance | Review the proposed diff for credentials, tokens, personal financial information, and other sensitive data. Check logging, permissions, storage, backups, sessions, and Demo/Sandbox isolation as applicable. For performance-sensitive work, define the measure and baseline, then compare results on a comparable device and build. |

Use the committed Wrapper and confirm task names for the affected modules and variants. See [Android test commands](https://developer.android.com/studio/test/command-line) and [Compose accessibility testing](https://developer.android.com/develop/ui/compose/accessibility/testing).

### Desired multi-device coverage

Select the applicable devices and API levels in the plan. The matrix describes desired coverage. The manual Android verification workflow runs debug instrumentation on one API 37 phone emulator. Verify device, emulator, and system image availability before execution.

| Configuration | Target API and coverage |
| --- | --- |
| Compact phone | API 26 for minimum SDK smoke testing and constrained layouts. Use a separately managed emulator or physical device. |
| Standard phone | Representative API 30 and 34 coverage, selected for affected platform behavior. |
| Large phone | API 37 for target SDK behavior and large phone layouts. |
| Tablet | Portrait and landscape. Prefer API 37 for target behavior and check medium and expanded windows, resizing, and split screen. |
| Foldable | Cover and unfolded configurations, including relevant posture changes and state retention. Prefer API 37 for target behavior. |
| Landscape phone | Use a relevant intermediate API or API 37. Verify compact height, keyboard insets, and rotation. |

For each executed device check, report the device or emulator profile, Android API level, screen or window dimensions, orientation and posture where applicable, commands or manual steps, and actual results. Record missing infrastructure, failures, and limitations. Redact device identifiers and sensitive artifacts. Android's [build-managed devices](https://developer.android.com/studio/test/managed-devices) support API 27 and higher. See [testing different window sizes](https://developer.android.com/training/testing/different-screens).

## Report formats

### Technical planning report

- Repository baseline and findings, requirements, proposed architecture or process design, affected files, and implementation sequence.
- Security and performance considerations, required and optional validation, and proposed device coverage.
- Acceptance criteria mapped to verification and proposed logical commit groups.
- Risks, assumptions, limitations, and decisions requiring approval.

### Implementation report

- Summary and architecture or implementation decisions, complete added, modified, and deleted file inventory, and a reviewable Git diff or patch.
- Acceptance evidence, executed validation commands and actual build, lint, test, and device results where applicable.
- Security and performance considerations, limitations, and any deviations from the approved plan.
- Proposed logical commit groups with exact file paths and final Git status. Leave changes unstaged for the developer.

## CI failures and merging

Verify GitHub Actions workflows, required checks, and branch protections before describing them as active. A green mergeability indicator does not establish that a check executed. Review actual failed checks and logs for the relevant revision, redact sensitive data, and prepare a correction plan before editing. After approval, Codex implements the scoped correction, reruns applicable local validation, and hands back an unstaged diff. The developer reviews and manually stages, commits, and pushes it, then verifies checks for the updated revision. Never bypass failures or weaken tests solely to obtain a successful result.

Keep automatic merging disabled. The developer performs the squash merge after required checks pass. See [GitHub's required status check guidance](https://docs.github.com/en/pull-requests/how-tos/merge-and-close-pull-requests/troubleshooting-required-status-checks).

## Post-merge synchronization and cleanup

1. Inspect the working tree, index, and local commits. Preserve developer work and stop for unexpected changes.
2. When authorized, run `git fetch origin --prune`. Compare local and remote `develop`. Stop for divergence, unexpected local commits, or incoming paths that collide with ignored local files.
3. When authorized, run `git switch --no-overwrite-ignore develop` and `git pull --ff-only origin develop`. Verify that local `develop` matches `origin/develop`.
4. Compare the integrated files or expected patch with the task change. A squash merge creates a different commit. Verify issue closure and remote task branch status when accessible, and report anything unverified.
5. After verifying integration, attempt local cleanup only when authorized. Use `git branch -d` for the completed branch. Retain the branch and report the reason if Git refuses. Never force-delete it.
