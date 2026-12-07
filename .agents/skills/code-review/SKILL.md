---
name: code-review
description: Review Vaultroid diffs for actionable correctness, architecture, security, financial, performance, and test findings with concrete evidence.
---

# Code review

Use for a requested read-only review of a Vaultroid diff or implementation. Route feature planning to the relevant design skill. Review authority covers findings and evidence only.

## Workflow

1. Read the [engineering instructions](../../../AGENTS.md) and [development workflow](../../../docs/development-workflow.md). Identify the authorized comparison, requirements, and changed paths. Inspect the diff and relevant callers without altering the reviewed files.
2. Trace affected behavior and failure paths. Prioritize correctness and regressions. Check dependency direction, Kotlin ownership and cancellation, Compose state and semantics, and maintenance or rendering costs where the change warrants them.
3. For banking or trust boundary changes, consult [fintech-security](../fintech-security/SKILL.md). Check precision, duplicate submission and retry behavior, authorization, sensitive data, and environment separation where affected.
4. Compare tests with the actual risks and inspect execution evidence. Distinguish confirmed defects from unverified concerns and required checks from optional suggestions. Treat unavailable evidence according to the repository validation rules.

## Completion

List concrete findings by severity with verified file and line, triggering condition, and impact. Explain the evidence gap when a conclusion depends on an unrun check. Report when there are no actionable findings. Leave edits, approval, and publication for their authorized workflows.
