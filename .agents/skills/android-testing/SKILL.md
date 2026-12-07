---
name: android-testing
description: Plan and verify Vaultroid Android test coverage, device selection, and execution evidence for changed behavior.
---

# Android testing

Use for test design, implementation, execution, or coverage assessment. Route build configuration, task-registration, and toolchain failures to [gradle-build](../gradle-build/SKILL.md).

Follow [AGENTS.md](../../../AGENTS.md) and the [development workflow](../../../docs/development-workflow.md) to confirm the authorized phase and scope.

## Workflow

1. Inspect affected behavior, existing tests, and actual variants. Use the [Android baseline](../../../docs/android-baseline-validation.md) as historical evidence. Map acceptance criteria and regression risks to proportional checks and classify them under the development workflow.
2. Choose cases for success, failure, and edge behavior. Cover pure logic, ViewModel state, coroutine cancellation, Flow emissions, and repository integrations with deterministic dispatchers, virtual time, synthetic fixtures, or mocked transports where relevant. Select Compose UI, instrumentation, accessibility, and adaptive checks for the behavior that changed.
3. Select devices for the affected API levels, form factors, and window states. Verify target identity, boot state, and authorized install and cleanup effects before a device run. Preserve existing app data and redact identifiers.
4. During planning, propose commands using read-only evidence. During authorized execution, confirm available tasks with gradle-build and use the committed Wrapper. Inspect fresh reports and counts. Distinguish executed tests from cached, up-to-date, skipped, or absent suites.

## Completion

Record criterion coverage, classifications, actual statuses, commands, report paths, and device coverage. Keep historical and template results separate from newly verified behavior. If required infrastructure is unavailable, report the blocker.
