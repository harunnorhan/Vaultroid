# Vaultroid engineering direction

**Approved December 31, 2026 · [Issue #51](https://github.com/harunnorhan/Vaultroid/issues/51)**

This is the authoritative record of Vaultroid's product and engineering decisions across development sessions, ChatGPT conversations and Codex tasks. It supersedes earlier Demo-first sequencing. Changes to strategy, architecture direction or acceptance criteria require explicit developer approval. Resolve conflicts with the developer before proceeding.

## Product and release decision

Vaultroid must deliver a professional Android banking experience through real Open Bank Project (OBP) Sandbox HTTP APIs. **Sandbox is the primary experience. Verified backend integration is mandatory for release.** Use synthetic data and test funds only. Make no production banking, regulatory compliance or real-money claims.

| Environment | Financial authority | Offline behavior |
| --- | --- | --- |
| Sandbox | The backend owns accounts, balances, transactions and operation outcomes. Only the server may execute financial operations. | Room is an offline read cache scoped to the provider, bank and authenticated user. Enforce session access, identify stale data and surface configuration or connectivity failures. Never invent balances, book local transfers or fall back to Demo. |
| Demo | An optional, isolated simulation uses local synthetic data and its own Room ledger. | Demo works independently and must never call Sandbox services. |

Configure the Sandbox endpoint and dedicated bank explicitly. Identify the active environment clearly and briefly. Isolate credentials, sessions, cached data and in-flight work across providers and users. Prevent stale responses and expired sessions from displaying or changing another user's data.

## Historical evidence

These checkpoints describe what was known on each date. Recheck the repository and current permissions before relying on them.

- **December 2, 2026.** The earlier API validation report predates the developer's reported approval of `CanCreateBank`. It cannot establish later entitlements or Android integration.
- **December 7, 2026.** The developer [provisioned and verified the dedicated Sandbox bank](obp-sandbox-bank-validation.md) through API Explorer. The record shows system-wide `CanCreateBank` and bank-scoped `CanCreateEntitlementAtOneBank` and `CanReadDynamicResourceDocsAtOneBank` for `vaultroid.bank`. Preserve both system settlement accounts. API Explorer authentication succeeded, while DirectLogin returned HTTP 401. The bank-scoped `CanCreateAccount` grant, user account provisioning, Android authentication and transfers remained unverified.
- **December 31, 2026.** [Issue #49](https://github.com/harunnorhan/Vaultroid/issues/49) closed and [PR #50](https://github.com/harunnorhan/Vaultroid/pull/50) merged into `develop` at `f8e3cdd2fb2f2933d98c35e5813acab319ad087c`. [Android CI](https://github.com/harunnorhan/Vaultroid/actions/workflows/android-ci.yml) passed on the PR (run 40) and after merge (run 41). The developer reported local cleanup complete. The [Android app](../README.md#current-implementation) still used local Demo authentication, accounts, history, transfers and cards. It offered no registration and made no OBP calls. The build still lacked `:core:network`, Retrofit, OkHttp and Demo/Sandbox flavors.

## Requirements for backend work

Before implementing a dependent feature, verify the actual Sandbox API version, endpoint contracts, authentication flow, authorization and permissions for each operation and identity. Record redacted HTTP results, server observations, limitations and blockers using the [development workflow](development-workflow.md#backend-evidence). Use only dedicated, authorized test users, banks and accounts. Never mutate shared public accounts.

The following are product requirements. Provider support must be demonstrated for each one.

- **Registration and identity.** Deliver real backend registration and authentication. Authorized provisioning may support development and testing. A pre-created account cannot satisfy registration acceptance. Any limitation of the intended sign-up experience requires an explicit developer-approved decision. Retrieve the authenticated user's profile, own accounts and balances.
- **Authentication security.** Verify the public-client OAuth authorization code flow with PKCE and the token lifecycle, including expiry, renewal, revocation and logout. If the client cannot meet the requirements securely, require an approved and verified trusted backend before proceeding. Never embed a consumer secret. Never request credentials in chat or expose secrets in source, APKs, logs or CI artifacts. Keep Sandbox-only development logins distinct from production authentication claims.
- **Financial data.** Verify the identity and account flow before expanding to paginated transaction history and cache synchronization. Reconcile balance and history changes with server records. Derive analytics from authoritative transactions.
- **Financial operations.** Verify ownership, exact amounts and currency, server authorization, required challenges, status and final results for transfers and other writes. Guard against concurrent and duplicate submissions. Treat ambiguous outcomes as unresolved. Check server status and reconcile before another attempt. Never automatically retry an ambiguous write without proven idempotency.
- **Cards and payments.** Verify actual read and write capabilities and permissions separately. Expose only supported operations. Never invent credentials, simulate Sandbox success or imply real card functionality.
- **Interactions.** Audit every visible control and navigation path. Implement the behavior or omit unsupported actions from the release experience. Remove dead buttons, misleading placeholders and false success states.

If OBP cannot support a required flow, document the gap and present options such as a trusted backend, a supported alternative provider or an explicit scope reduction. Obtain developer approval before changing direction or omitting a requirement. Keep the gap open until resolved. Never count an unsupported flow as integrated.

## Mandatory sequence after Issue #51

1. **Full repository architecture audit.** Recheck dependencies, bindings, data ownership and all existing features. Decide what to retain, adapt or replace. Preserve sound code and avoid speculative refactoring.
2. **OBP capability and permission audit.** Verify contracts and current grants against the intended Sandbox. Confirm dedicated test resources and provision additional resources only when authorized.
3. **Backend integration architecture and roadmap.** Define secure provider and network boundaries, authentication, session isolation, cache policy and reconciliation. Keep capability findings and the roadmap in separately versioned documents. Preserve dated observations.
4. **Real registration and account access.** Prove a vertical slice from registration through login, profile retrieval and the user's own accounts and balances in the Android app.
5. **Integration of existing features.** Revisit onboarding, session handling, Home, accounts, history, transfers and cards against verified capabilities. Validate each adapted flow with server evidence.
6. **Functional UI and financial security audit.** Check all interactions, navigation, authorization, privacy, session transitions and financial failure paths.
7. **End-to-end Sandbox verification.** Demonstrate the release evidence below.
8. **Remaining financial features.** Proceed only within approved architecture and verified provider capabilities.

Payments and unrelated feature or UI development remain deferred through step 7.

## Release evidence

Demonstrate the real Android journey in the authorized Sandbox. Register, sign in, retrieve the profile and owned accounts, execute an authorized test transaction and reconcile its status with server-updated balances and history. Reinstall the app, sign in again and verify the same server records. Cover failure, offline use, expiry, cancellation, ambiguous outcomes, privacy and session isolation.

Report evidence for Demo, mocked APIs and live Sandbox separately. Only live end-to-end evidence establishes integration. CI alone cannot establish it. Report unexecuted checks, blockers and decisions explicitly. Never derive completion percentages from closed issues.

## Continuity and change control

At every new Vaultroid conversation and before planning or implementation, read this record, [AGENTS.md](../AGENTS.md) and the [development workflow](development-workflow.md). Verify the current branch, working tree, index, baseline, issue, PR, CI revision and unresolved blockers before proposing work. Identify anything that could not be verified.

Retain Kotlin, Jetpack Compose, MVVM with unidirectional data flow, Clean Architecture, Hilt and Coroutines/Flow. Justify new dependencies in the plan and obtain approval. Start with read-only planning. Require explicit plan approval and a separate implementation instruction. Preserve local and hosted quality gates, developer-managed publication and non-destructive Git rules. For UI changes, include representative, privacy-safe PR evidence at 210 px for phones and 860 px for tablets.
