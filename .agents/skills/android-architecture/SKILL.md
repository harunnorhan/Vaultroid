---
name: android-architecture
description: Design Vaultroid module boundaries, domain contracts, model mappings, and dependency injection for incremental Android features.
---

# Android architecture

Use for a feature boundary, module split, repository contract, or composition root. Route target mismatches and Gradle syntax to [gradle-build](../gradle-build/SKILL.md).

## Workflow

1. Read the [engineering instructions](../../../AGENTS.md) and check the authorized phase in the [development workflow](../../../docs/development-workflow.md). Inventory actual modules in [settings](../../../settings.gradle.kts) and trace the affected flow before proposing a split.
2. Draw the smallest useful dependency change. Keep domain code independent of Android and infrastructure. Put repository contracts at the domain boundary, implementations in data, and composition in the app. Keep presentation dependent on domain contracts.
3. Trace inputs and outputs through network DTOs, persistence entities, domain models, and UI models. Map at the owning boundaries. For MVVM and unidirectional data flow, let the UI send actions to the ViewModel and render immutable state.
4. Use constructor injection and bind implementations at the composition root. Use Hilt when available or explicitly in scope. Add an abstraction only when it clarifies ownership, isolates infrastructure, or makes a real boundary testable.

## Completion

Record current and proposed dependency edges, boundary owners, affected files, and behavior to preserve. Check for cycles and infrastructure imports in domain code. Cover mapping and failure behavior at the changed boundary. If approval covers planning only, deliver the design and validation plan for review.
