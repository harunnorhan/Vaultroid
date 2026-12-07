---
name: gradle-build
description: Diagnose Vaultroid Gradle configuration, Wrapper and JVM compatibility, dependencies, Android variants, build tasks, and build performance.
---

# Gradle build

Use for build-system diagnosis and approved Gradle changes. Route test coverage, assertions, and device-selection policy to [android-testing](../android-testing/SKILL.md).

Follow [AGENTS.md](../../../AGENTS.md) and the [development workflow](../../../docs/development-workflow.md) to confirm the authorized phase and affected variants.

## Workflow

1. Inspect settings, affected module builds, the version catalog, Wrapper, daemon criteria, and active variants. Consult the [Android baseline](../../../docs/android-baseline-validation.md) for historical findings. Verify current settings before relying on old results.
2. Check the distribution pin and Wrapper JAR integrity separately. Distinguish AGP built-in Kotlin, Gradle's embedded Kotlin, and the Compose compiler. Check daemon and launcher JVM compatibility separately from application bytecode targets.
3. In planning, propose task and dependency discovery without initializing Gradle. During authorized execution, use the committed Wrapper to confirm available tasks and resolved classpaths. Verify release test availability directly. Keep dependency resolution and provisioning within scope.
4. Choose the smallest authorized change and command set. Preserve catalog ownership and built-in Kotlin. Introduce modules, convention plugins, or flavors incrementally when approved. For performance work, compare cold or warm runs under equivalent conditions and check configuration-cache behavior.

## Completion

Record the diagnosis, actual task outcomes, exit codes, warnings, and output paths. Verify relevant packaged metadata, signing state, and optimizer evidence. Distinguish assembly, test execution, cache reuse, and production signing. Report missing prerequisites as blockers.
