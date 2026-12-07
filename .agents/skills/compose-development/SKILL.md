---
name: compose-development
description: Design Vaultroid Compose and Material 3 UI, including state and events, navigation, accessibility, adaptive layouts, and rendering performance.
---

# Compose development

Use for Compose screens or components, design-system integration, navigation UI, semantics, or adaptive rendering. Route repository DTO mapping to [android-architecture](../android-architecture/SKILL.md) and coroutine ownership to [kotlin-development](../kotlin-development/SKILL.md).

## Workflow

1. Read the [engineering instructions](../../../AGENTS.md) and confirm scope in the [development workflow](../../../docs/development-workflow.md). Identify current screen states and use the existing [Vaultroid Material 3 theme](../../../app/src/main/java/io/github/harunnorhan/vaultroid/ui/theme/Theme.kt) and any shared components already available.
2. Trace events from the UI to their owner and trace immutable state back to rendering. Hoist state and expose event callbacks on reusable composables. Collect screen flows with lifecycle awareness. Let the host coordinate navigation and give the screen only the callbacks it needs.
3. Check meaningful labels and semantics, focus order, touch targets, contrast, and scalable text. Plan around available window size, insets, and posture where relevant for phones, tablets, and foldables.
4. For a rendering performance issue, establish the affected interaction and measure the relevant behavior before changing the implementation. Prefer targeted fixes supported by recomposition or runtime evidence.

## Completion

Record the state and event contract, accessibility behavior, and affected layouts or postures. Use [android-testing](../android-testing/SKILL.md) for proportionate UI and device checks. Report actual findings separately from planned coverage and stay within the approved phase.
