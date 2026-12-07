---
name: obp-integration
description: Design Vaultroid Open Bank Project sandbox adapters and contract checks for endpoints, entitlements, authentication, pagination, and errors.
---

# OBP integration

Use for OBP endpoint contracts, sandbox configuration, entitlements, and adapter behavior. For cross-provider security and monetary controls, use [fintech security](../fintech-security/SKILL.md). Follow the [engineering instructions](../../../AGENTS.md) and [development workflow](../../../docs/development-workflow.md) for authority and validation.

## Workflow

1. Start with the [OBP sandbox bank validation](../../../docs/obp-sandbox-bank-validation.md). Record the endpoint and version, dedicated `vaultroid.bank` scope, evidence source, and operation-specific authentication and entitlements. Treat DirectLogin, app OAuth2 and PKCE, customer account provisioning, and transfers as unvalidated. Provider or developer permissions do not establish application permissions.
2. Require explicit Sandbox configuration and surface configuration or connectivity failures. Keep Demo on a simulated repository without an OBP transport. Use synthetic fixtures and mocked transports for contract checks. Skill activation grants no authority to call OBP or access credentials. Preserve shared and settlement accounts.
3. When authorized and available in the project, keep Retrofit routes, OkHttp transport, and Kotlinx Serialization DTOs in the data layer. Map DTOs and errors at the repository boundary. Use verified pagination semantics and distinguish authentication, authorization, contract, and connectivity failures.
4. Treat ambiguous transaction outcomes as unresolved. Reconcile the operation using an approved read path before any retry. Require verified idempotency semantics before enabling retries of mutations.

## Completion

Record observed and unverified contracts and entitlements. Verify applicable success, pagination, payload and error mapping, isolation, and ambiguous outcome behavior with synthetic evidence. Report any unresolved provider capability as a dependency for the affected operation.
