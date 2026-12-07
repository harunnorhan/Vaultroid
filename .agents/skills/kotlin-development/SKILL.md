---
name: kotlin-development
description: Design Vaultroid Kotlin logic with explicit state ownership, structured concurrency, Flow, cancellation, nullability, and error handling.
---

# Kotlin development

Use for Kotlin behavior, state ownership, coroutine and Flow boundaries, nullability, or error handling. Route screen layout and UI semantics to [compose-development](../compose-development/SKILL.md).

## Workflow

1. Read the [engineering instructions](../../../AGENTS.md) and confirm the authorized phase in the [development workflow](../../../docs/development-workflow.md). Trace callers and identify who owns each job, mutable state value, and result.
2. Keep types and responsibilities focused. Make absent data explicit, resolve nullable values at the boundary where their meaning is known, and add an interface only when a real contract needs one.
3. Give coroutine work an owning scope, such as `viewModelScope` for screen work. Keep the mutable Flow private and expose read-only state. Check whether upstream or downstream owns collection and whether cancellation can leave a partial update.
4. Map expected failures to typed results where callers handle them differently. Rethrow `CancellationException` when catching broad failures. Review helpers such as `runCatching` for paths that could accidentally convert cancellation into a normal result.

## Completion

State the ownership and concurrency decisions, then cover success, expected failure, cancellation, and relevant null or boundary inputs. Use [android-testing](../android-testing/SKILL.md) to select checks and report what actually ran. Return a plan only when implementation is pending approval.
