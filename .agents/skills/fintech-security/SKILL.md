---
name: fintech-security
description: Assess Vaultroid trust boundaries and safeguards for authentication, sessions, sensitive data, monetary correctness, retries, and environment isolation.
---

# Fintech security

Use for application security controls or financial invariants. For provider contracts and entitlements, use [OBP integration](../obp-integration/SKILL.md). Follow the [engineering instructions](../../../AGENTS.md) and [development workflow](../../../docs/development-workflow.md) for authority and validation.

## Workflow

1. Trace sensitive data across devices, storage, logs, and transport. Identify who can read, write, or replay it. Use synthetic fixtures and redact diagnostics. Keep privileged secrets out of source, fixtures, and APKs.
2. Separate local reauthentication from server session authorization. Define expiry, refresh coordination, and logout cleanup. Evaluate Android Keystore for protecting local keys and BiometricPrompt for local reauthentication when the threat model calls for them.
3. Before sensitive persistence or network integration, check storage, cloud backup and device transfer, permissions, and HTTPS enforcement across supported Android versions. Use the [Android baseline](../../../docs/android-baseline-validation.md#security-and-configuration) for known starting conditions.
4. Define exact decimal amounts or integer minor units, currency, and the rounding point and mode. Trace duplicate submissions and timeouts. Preserve an operation's identity for a safe retry and reconcile ambiguous outcomes before attempting another submission.
5. Verify Demo uses synthetic data and cannot reach a Sandbox transport. Require explicit Sandbox configuration and surface failures without falling back to Demo.

## Completion

Record the affected trust boundaries, safeguards, and residual risks. Report actual evidence for applicable cases such as session expiry and logout, backup and TLS behavior, redaction, rounding boundaries, duplicate submissions, ambiguous outcomes, and environment isolation.
