# Open Bank Project Sandbox capability matrix

[Issue #53](https://github.com/harunnorhan/Vaultroid/issues/53) · Evidence through 2 January 2027 · [Android architecture audit](architecture-audit.md)

**Demonstrated outside the product.** A dedicated test user registered and activated through the provider. External Sandbox sessions verified identity and account access. The Customer independently retrieved one owned account with a server balance of EUR 0.00. The Administrator was denied its owner view. The Android product still has no OBP integration.

**First Android blocker.** The external OAuth probe stopped at audience validation. Profile retrieval under that flow, secure renewal, logout and revocation remain open. A successful development login cannot satisfy those requirements.

[Permissions](#3-instance-bank-and-permissions) · [OAuth](#5-oauth-pkce-and-token-lifecycle) · [Accounts](#7-account-provisioning-ownership-and-views) · [Transfers](#10-transfer-requests-challenges-and-reconciliation) · [Cards](#12-customers-and-cards) · [Payments](#13-payments) · [Open decisions](#15-decisions-and-verification-still-owed)

## 1. Environment and evidence rules

Use only the [OBP API Sandbox](https://apisandbox.openbankproject.com/) and existing bank `vaultroid.bank`. The public service and bank names below identify the environment. Historical `{bankId}` refers to a different bank context. All identities, account numbers, resource IDs and financial references are omitted. Examples describe contracts, never credentials or executable authorization.

| Classification | Meaning |
| --- | --- |
| DOCUMENTED | A published instance contract or pinned source describes the behavior. Source is identified where it qualifies or conflicts with the contract. |
| HISTORICALLY VERIFIED | A dated earlier observation, restricted to its original identity, bank and resources. |
| LIVE-VERIFIED | Observed on the intended instance for the stated actor and operation. Empty reads prove collection access only. |
| PERMISSION-BLOCKED | An effective role check or operation denied the tested scope. This does not establish a global limitation. |
| UNTESTED | No successful execution evidence for the stated operation or context. Explicit stops and partial results are recorded separately. |
| CONFIRMED UNSUPPORTED | Requires affirmative evidence for the exact capability, version and scope. No broad unsupported finding is inferred from absence, a denial or one failed request. |

### How to read the contracts

- Unless prefixed with `/obp/` or `/berlin-group/`, API paths are relative to **`/obp/v5.1.0`**. Substitute `{bank}` with `vaultroid.bank`. `{A}` means `/banks/{bank}/accounts/{accountId}`, `{V}` means `{A}/{viewId}`, and `{R}` means `{V}/transaction-request-types/{type}/transaction-requests`. Keep the bank, source account and granted view fixed across each request. GETs have no body.
- The path gives the reference contract version. Where the execution record did not retain the requested path or version, the reference is a mapping only. **Unreported dates, HTTP statuses, error codes and served versions are unknown.** No timestamps or per-call status codes are inferred from aggregate success, documentation or implementation. Record `x-obp-version-served` separately when available.
- A row describing only a contract is **DOCUMENTED** and operationally **UNTESTED**, with no execution date, HTTP result or served version. Each section identifies the source and any narrower live result. Response fields are the relevant subset. Moderation can remove fields.
- **Administrator** and **Customer** denote separate developer-controlled test login identities. An OBP bank Customer is a separate resource identified by `customer_id`. A user entitlement, a consumer scope, a bank role and a view action grant different authority. Ordinary Customer operations must work without Administrator substitution.
- Sources are the developer's dated checkpoints and accepted corrections, the two sanitized OAuth run summaries, the accepted V2/V3 verifier results and earlier public discovery. External reports and tools are outside the repository. No fresh calls were made for documentation. [Instance contracts](https://apisandbox.openbankproject.com/obp/v3.1.0/resource-docs/v5.1.0/obp), [Swagger](https://apisandbox.openbankproject.com/obp/v3.1.0/resource-docs/v5.1.0/swagger), [v6 contracts](https://apisandbox.openbankproject.com/obp/v3.1.0/resource-docs/v6.0.0/obp) and [v7 contracts](https://apisandbox.openbankproject.com/obp/v3.1.0/resource-docs/v7.0.0/obp) supply the endpoint descriptions. Source links pin the revision reported by the instance.

## 2. Historical checkpoints

### 2 December 2026

HISTORICALLY VERIFIED from the developer's supplied summary of the earlier validation report. The authenticated reads concerned shared test resources. They establish neither ownership at the dedicated bank nor current grants.

| Method and path at the time | Observed result and boundary |
| --- | --- |
| `GET /obp/v4.0.0/banks`, `GET /obp/v5.1.0/well-known` | Both HTTP 200. Public discovery only. |
| `POST /obp/v6.0.0/my/logins/direct`, `GET /obp/v4.0.0/users/current` | HTTP 201 then 200. Development login and user read. |
| `POST /obp/v5.1.0/entitlement-requests`, `GET /obp/v5.1.0/my/entitlements` | HTTP 201 then 200 with empty grants. Request acceptance did not grant authority. |
| `GET /obp/v1.2.1/accounts/private`, `GET /obp/v1.2.1/banks/{bankId}/accounts/{accountId}/{viewId}/account` | Both 200. Shared private access and duplicate view entries. |
| `GET /obp/v1.2.1/banks/{bankId}/accounts/{accountId}/{viewId}/transactions` | 200. Signed decimal strings. Two 10-row pages using `obp_limit` and second-page `obp_offset` of 10 produced 20 distinct transaction IDs. |
| `GET /banks/{bankId}/accounts/{accountId}/{viewId}/transactions/{transactionId}/transaction` at the historical bank | 200. One historical detail read. |
| `GET /banks/{bankId}/accounts/{accountId}/{viewId}/transaction-request-types`, `GET /banks/{bankId}/transaction-request-types` at the historical bank | Account view returned 400 / `OBP-20022`. Bank returned 200 with seven types. No transfer executed. |

The developer reported that Keycloak advertised S256 but did not recognize the consumer. OBP OIDC recognized it. Callback and exchange were unverified then. Some v5.1.0 requests reported v5.0.0. Do not apply that version to every response.

### 7 December 2026

The [dedicated bank validation](obp-sandbox-bank-validation.md) records the later API Explorer checkpoint. `GET /banks/{bank}` first returned 404 / `OBP-30001`. The original `POST /banks` response is unavailable. A repeated submission reportedly returned 400 and the subsequent read confirmed the bank. Preserve the bank and both protected settlement accounts.

The developer held system-wide `CanCreateBank` and bank-scoped `CanCreateEntitlementAtOneBank` and `CanReadDynamicResourceDocsAtOneBank`. DirectLogin returned 401 at this checkpoint. Account creation authority and application authentication were then unresolved. These historical results are retained even where later evidence differs.

## 3. Instance, bank and permissions

### Earlier public discovery on 2 January 2027

| Operation | Observed HTTP and served version | LIVE-VERIFIED result |
| --- | --- | --- |
| [GET /root](https://apisandbox.openbankproject.com/obp/v5.1.0/root) | 200, served version unknown | Body reports v5.1.0, mapped connector and [revision aac5b10a](https://github.com/OpenBankProject/OBP-API/tree/aac5b10a10ea471fd3ac41fef4b2b728a1275c85). |
| [GET /api/versions](https://apisandbox.openbankproject.com/obp/v5.1.0/api/versions) | 200, v5.0.0 | Scanned versions include Berlin Group v1.3 and v2. Advertising an API says nothing about execution. |
| [GET /banks/{bank}/transaction-request-types](https://apisandbox.openbankproject.com/obp/v5.1.0/banks/vaultroid.bank/transaction-request-types) | 200, v5.0.0 | Seven bank types. Account-level authorization is separate. |

The v5.1.0 surface inherits handlers from multiple versions. Compare requested version, served header, payload and handler independently. The exact cause of any individual discrepancy remains unverified.

### Administrative evidence

| Method and path | Required context and contract | Evidence and limitation |
| --- | --- | --- |
| `GET /users/current`, `GET /banks/{bank}` | Authenticated developer profile and bank identity | LIVE-VERIFIED on 1 January 2027. Both 200. Developer identity and existing bank confirmed. |
| `GET /my/entitlements` | Signed-in user, roles and bank scopes | Developer reported the three December grants plus `CanCreateAccount` and `CanGetSettlementAccountAtOneBank` on 1 January. Raw scopes and full effective-role booleans were unavailable. Later checks supersede the account-creation report. |
| `GET /banks/{bank}/settlement-accounts` | Administrator, `CanGetSettlementAccountAtOneBank` | LIVE-VERIFIED on 1 January. Effective read allowed. Incoming and outgoing accounts present with protective labels and EUR 0.00 each. No subsequent balance is inferred. |
| `GET /obp/v7.0.0/banks/{bank}/my/roles/{roleName}` | Same user and consumer as intended action. Inspect `caller.application_only`, `held_by.user`, `held_by.consumer`, `scopes_required` and `allowed`. | A09 assessed effective authority. Later assignment confirmed create-account permission. Historical-transaction and card-creation checks denied. Do not infer missing consumer booleans. |
| `GET /my/entitlement-requests`, `POST /entitlement-requests` | Administrator's own requests. Submit bank and role only after separate approval. | No current request inventory retained. A pending or accepted request is distinct from a grant. |
| `POST /users/{userId}/entitlements` | Administrator assigning `role_name=CanCreateAccount` at `bank_id=vaultroid.bank` under `CanCreateEntitlementAtOneBank` | LIVE-VERIFIED. V2 lacked the reported account grant. The approved V3 assignment returned 201, effective readback returned 200 allowed, and the operation journal reached RECONCILED. No repeat assignment. |

For each future operation verify effective authority on the intended bank and consumer, including required consumer scopes. An Administrator's ability to create an account for another user does not convey access to that user's private view.

## 4. Consumer, registration and activation

| Evidence | Contract and scope | Result and follow-up |
| --- | --- | --- |
| B05, 1 January developer review | Existing consumer in the provider portal, enabled status and exact registered Android redirect | LIVE-VERIFIED for existence, enabled state and redirect match. Application type, approval, issuer association, effective public-client classification and consumer-specific PKCE enforcement were not supplied. |
| B09, 1 January | Provider-hosted self-registration with independently controlled synthetic details and developer acceptance of terms | LIVE-VERIFIED by the developer. A new test user registered without administrative provisioning. Hosted page and submission HTTP details were not retained here. |
| B10, 1 January | Provider email activation and resulting hosted identity display | LIVE-VERIFIED by the developer. The provider displayed the new identity. Later external login corroborated login eligibility. Canonical OIDC-to-OBP mapping remains open. |

The first Android slice must support actual user registration and a secure return to the app. A pre-created user, an OBP bank Customer record, or assigning an account cannot satisfy registration. Preserve unresolved provider-hosted handoff, cancellation, duplicate submission and ambiguous activation handling. Do not register another Customer for this audit.

## 5. OAuth, PKCE and token lifecycle

The frozen, external Android probe targeted [OBP Sandbox OIDC](https://apisandbox-oidc.openbankproject.com/obp-oidc). OIDC paths here are relative to that issuer. The evidence is the two accepted H6 run summaries and the reviewed `ProbeConfig.kt`, `OidcClient.kt` and `IdTokenValidator.kt` in the disposable probe. No discarded token was recovered.

| Step | Contract and verification | Observed result |
| --- | --- | --- |
| B11 discovery and redirect | `GET /.well-known/openid-configuration`, browser `GET /auth` with code flow, exact redirect, state, nonce and S256 challenge. Validate one callback against the active attempt. | Both attempts verified issuer/endpoints, code and S256 discovery, exact redirect and state. These checks alone do not establish nonce validation. |
| Code exchange | `POST /token` with authorization-code grant, matching redirect, client identifier and verifier, without embedded secret | Both exchanges HTTP 200. Refresh issuance observed. No retry or use as proof of validated identity. |
| First key check | `GET /jwks`, trusted endpoint, unique key identifier, eligible RSA signing key and RS256 | Stopped at KEY. Public inspection identified a 2048-bit modulus encoded in 257 bytes with a redundant leading zero. Original token and selected key relationship unavailable. |
| Second key and claim checks | Same endpoint. One JWKS retrieval, HTTP 200. Exact issuer-specific normalization preserved the unsigned 256-byte value. | Normalization observed. Signature and exact issuer passed by validator order. AUDIENCE failed. The compatibility path was confined to the probe. |
| B12 profile | `GET /obp/v5.1.0/users/current` with the validated session. Compare expected user, provider, subject relationship and roles. | NOT RUN. Protected request was gated. DirectLogin profile evidence is separate. |
| B13 expiry and renewal | Token lifetime enforcement and `POST /token` using refresh grant with verified client binding, expiry, rotation or sender constraint and replay handling | UNTESTED. Issuance alone proves none of these lifecycle properties. |
| B14 logout and revocation | Verify the issuer's end-session and revocation contracts, client authentication and effective invalidation | BLOCKED. Metadata advertised secretless exchange but secret-based revocation authentication (`client_secret_basic`, `client_secret_post`). No safe public-client revocation demonstrated. Both runs closed local state only. |

**B11 remains PARTIALLY VERIFIED — BLOCKED.** The strict validator accepts the configured nonblank client identifier as the audience string or sole array entry. Absent, malformed, different or additional audiences fail this policy. The actual claim and provider-side cause are unavailable. Authorized party, subject, nonce, lifetime and any token-hash check follow the failed comparison and remain unverified in that attempt. A matching `azp` cannot override a failed `aud`.

The public key encoding conflicts with [RFC 7518 §6.3.1.1](https://www.rfc-editor.org/rfc/rfc7518.html#section-6.3.1.1). Obtain provider correction and consumer/issuer clarification before reconsidering the frozen harness. Preserve [OIDC identity validation](https://openid.net/specs/openid-connect-core-1_0.html#IDTokenValidation) and [refresh-token protection](https://www.rfc-editor.org/rfc/rfc9700.html#section-4.14). No privileged secret belongs in the app. If public-client requirements cannot be met, require an explicitly approved, verified trusted backend that still validates identity and audience. No issuer change or backend architecture is approved here.

## 6. DirectLogin and external tooling

**Sandbox test infrastructure only.** The accepted corrected V2 A01–A08 batch returned eight successful HTTP responses with zero retries. The verifier checked separate enrollments, distinct independently pinned identities and ephemeral sessions. A shared email alone could not identify either user. Tests checked identity, token separation and unexpected Customer grants. Individual response codes and served versions were not supplied in the accepted aggregate.

| Actor and operation | Required input and response | Accepted result |
| --- | --- | --- |
| Administrator then Customer, `POST /obp/v6.0.0/my/logins/direct` | Documented DirectLogin header with locally supplied user and consumer authentication material. Returns a development session token. | LIVE-VERIFIED once for each identity in V2. Keep authentication material out of app, evidence and command arguments. |
| Each session, `GET /users/current` | Authenticated profile, exact expected name, email, provider and immutable user ID | Both identities verified independently. No administrative fallback or OAuth subject proof. |
| Each session, `GET /my/entitlements` | Role name and bank scope per record | Administrator grant gap led to A09. Customer reported zero entitlements in V2. No perpetual absence of grants inferred. |
| Customer, `GET /banks/{bank}/accounts-held` and `GET /banks/{bank}/accounts/private` | Held and accessible account collections | Both empty **before** provisioning. These were valid authorized reads. Later Explorer observations supersede the counts. |

The V3 Customer provisioning attempt stopped before the account endpoint. It returned 201 for DirectLogin and 200 for current user, then failed exact identity matching. **Zero account creation requests and no provisioning reservation.** The mismatched field remains unknown. Preserve the reconciled entitlement journal. A prior V2 success cannot waive the V3 identity check.

R02 diagnostics were stopped. Synthetic single-use authorization tests establish no real-record verdict. Persistent Keychain authorization was discussed and approved narrowly for the external diagnostic, but the effective real-record ACL state and any continuing access remain unresolved. Do not infer access, remediation or a successful correction. Preserve the existing enrollments, pins, executable and journal until separately reviewed.

**Credential follow-up.** The developer must review and rotate previously exposed credentials through the appropriate provider and local controls, assess retained sessions and verify any persistent executable access. Rotation and revocation are unconfirmed. Do not reproduce secrets in the audit, repository, build output or review evidence.

## 7. Account provisioning, ownership and views

**2 January 2027, developer-reported API Explorer evidence.** The Administrator successfully created the dedicated Customer account through Explorer after the failed V3 attempt. Subsequent independent Customer reads established ownership, access and balance. The creation response alone was insufficient. Reference paths below follow the audited contracts. Except where supplied, the actual Explorer request versions, served versions, statuses and exact payloads were not retained.

| Operation and actor | Required authority and contract | Evidence and next constraint |
| --- | --- | --- |
| Administrator `PUT {A}` with new ID | `CanCreateAccount` for another human user at the bank. Explicit `user_id`, label, product code, zero initial balance, currency, branch and routings. Response includes account, user and balance fields. | LIVE-VERIFIED through Explorer. Actual HTTP status unknown. Swagger's 200 and the handler's 201 are contract observations only. Never repeat creation to fill a missing status. |
| Customer `GET /banks/{bank}/accounts-held` | Authenticated holder. Check bank and account membership. | LIVE-VERIFIED. **One owned account.** |
| Customer `GET /banks/{bank}/accounts/private` | Authenticated private access. Compare account IDs, deduplicate views. | LIVE-VERIFIED. **One accessible private account.** Access alone does not establish ownership. |
| Customer `GET {A}/views/owner` and `GET {A}/views/owner/balances` | Authorized owner view. Balance requires `can_see_bank_account_balance`. Inspect balance type, currency and decimal amount. | Independent account and balance verification. Authoritative **EUR 0.00**. Available funds and transfer eligibility cannot be inferred. |
| Administrator `GET {A}/views/owner` | Same private view required even with bank roles | PERMISSION-BLOCKED as expected. **HTTP 403 / OBP-20017**. This verifies one negative boundary. |
| Customer `GET /obp/v6.0.0/banks/{bank}/accounts/{accountId}/owner/account` | Granted view. Inspect `views_available`, view IDs, public flags and `allowed_actions`. | LIVE-VERIFIED. Six private views and no public views reported. The caller-visible set is not a bank-wide inventory. |
| Customer `GET {A}/views` | Requires `can_see_available_views_for_bank_account` on an applicable view | PERMISSION-BLOCKED. **OBP-20022**. HTTP status unknown. The full account's embedded view list is a separate read. |
| Customer `GET {V}/transaction-request-types` | Requires `can_see_transaction_request_types` on the chosen view. Expected type values and charges. | PERMISSION-BLOCKED. **OBP-20022**. HTTP status unknown. This does not establish whether a payment could be initiated. |
| Customer `GET {V}/funds-available?amount={amount}&currency={currency}` | `can_query_available_funds`, amount and currency, returns answer and date | DOCUMENTED / UNTESTED here. Do not substitute this permission for either observed denial. |

**Unresolved naming discrepancy.** The v6.0.0 `allowed_actions` observation included camelCase permission naming. The two operation denials identify snake_case requirements. The complete per-view arrays and a verified cross-version correspondence are unavailable. Preserve the original spelling in future sanitized evidence. Do not automatically convert strings, combine rights across views or treat a similar-looking action as an effective grant. Verify exact instance, view, consumer and operation before relying on it.

The [account creation handler](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/v5_0_0/Http4s500.scala#L618-L689) validates IDs, zero opening balance and routing uniqueness, then assigns the holder and refreshes access. A duplicate ID needs reconciliation with the original account. [Balance checks](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/v5_1_0/Http4s510.scala#L3630-L3677), [v6 view representation](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/v6_0_0/JSONFactory6.0.0.scala#L2296-L2321) and [view listing](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/v5_0_0/Http4s500.scala#L1985-L2002) explain why the operations must be assessed separately.

## 8. Balances, transaction history and details

The dedicated Customer's history and transaction request collection were both **empty** in the accepted account follow-up. These are successful reads. Neither proves how a populated response is ordered, moderated or linked. HTTP statuses and served versions for those reads are unknown.

| Operation | Customer contract | Status and required evidence |
| --- | --- | --- |
| `GET {A}/views/owner/balances` | Compare returned account and `balances[].type`, currency and amount. [Mapped booked balance](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/bankconnectors/LocalMappedConnector.scala#L1191-L1207) comes from the account as `interimBooked` in source. | LIVE-VERIFIED for EUR 0.00. The exact live type label was not supplied. Preserve exact decimal scale. A missing balance type stays unknown. Recheck after every authorized movement. |
| `GET {V}/transactions` | Authorized account view. Read `transactions[]`, signed value, currency, dates, description and new balance where visible. | LIVE-VERIFIED empty history. Field visibility and filtering on populated rows remain UNTESTED on this account. |
| `GET /my/banks/{bank}/accounts/{accountId}/transactions` | Owner core history using URL query parameters. Separate response contract. | DOCUMENTED / UNTESTED. Do not mix its page state with the full view endpoint. |
| `GET {V}/transactions/{transactionId}/transaction` | Authorized view, specific account and booked transaction ID. Verify transaction identity, account, value, posted/completed times and new balance. | HISTORICALLY VERIFIED elsewhere. Dedicated detail UNTESTED. Check field moderation and deployment-specific certificate requirements. |

**Pagination proof still required.** The [full and core handlers](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/v3_0_0/Http4s300.scala#L691-L754) read HTTP headers and query parameters respectively. For full history, retain `obp_limit`, `obp_offset`, `obp_sort_direction`, `obp_from_date` and `obp_to_date` as the historical/header contract. Verify which inputs the served route honors. Use a fixed window on dedicated data, compare adjacent pages with a combined control, check equal-time rows, and deduplicate by provider, bank, account and transaction. Verify refresh after insertion, gaps, duplicates, detail consistency and end-of-list behavior before relying on incremental sync.

## 9. Beneficiaries and counterparties

The Customer must have the source account and view. The following [explicit counterparty routes](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/v4_0_0/Http4s400.scala#L2926-L3075) are DOCUMENTED / UNTESTED. Contacts inferred from history do not establish beneficiary approval.

| Contract | View permission | Request, result and constraint |
| --- | --- | --- |
| `GET {V}/counterparties` | `can_get_counterparty` | Returns explicit counterparties for the account/view. The handler calls `getOrCreateMetadata`. Assess that side effect before including it in any read-only batch. |
| `GET {V}/counterparties/{counterpartyId}` | `can_get_counterparty` | Verify returned ID, originating bank/account/view, beneficiary flag and bank/account routing. Reject ambiguous destinations. |
| `POST {V}/counterparties` | `can_add_counterparty` | Scoped unique name, description, currency, bank/account/branch routing schemes and addresses, `is_beneficiary` and bespoke fields. Verify returned ID, scope and exact routing independently. |
| `DELETE {V}/counterparties/{counterpartyId}` | `can_delete_counterparty` | [Removal](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/v4_0_0/Http4s400.scala#L4247-L4263) includes metadata. Confirm subsequent absence. No general safe edit or atomic replacement contract was established. |

Managing a counterparty does not authorize a payment. For a beneficiary-only view, verify the stored beneficiary on that same view. [COUNTERPARTY resolution](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/bankconnectors/LocalMappedConnectorInternal.scala#L1288-L1350) uses the ID and applicable limits. [SEPA resolution](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/bankconnectors/LocalMappedConnectorInternal.scala#L1489-L1522) matches a source-account beneficiary by IBAN. Validate uniqueness before relying on routing. No public, shared or settlement account may serve as a test payee.

## 10. Transfer requests, challenges and reconciliation

The public bank read returned `ACCOUNT`, `ACCOUNT_OTP`, `SANDBOX_TAN`, `SEPA`, `COUNTERPARTY`, `SIMPLE` and `FREE_FORM`. The [account-level permission denial](#7-account-provisioning-ownership-and-views) prevents treating the list as a grant. Enabled request handling, supported type, eligible payer, destination, funds, limits and fees must all be established independently.

| Operation | Required Customer access and contract | Status and next step |
| --- | --- | --- |
| `GET {V}/transaction-requests` | `can_see_transaction_requests`. Read status, request IDs, details, charges and links when present. | LIVE-VERIFIED empty collection. [v5.1 handler](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/v5_1_0/Http4s510.scala#L866-L891) treats query parameters as attribute filters. Do not assume transaction pagination applies. Check the populated envelope before mapping `transaction_requests` vs `transaction_requests_with_charges`. |
| `POST {R}` with `type=ACCOUNT` | Granted source view, positive decimal string `value.amount`, source `value.currency`, `to.bank_id`, `to.account_id`, description. | DOCUMENTED / UNTESTED. [Creation handler](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/v4_0_0/Http4s400.scala#L3241-L3326) can return 201. Inspect ID, type, source, details, status, charges, challenges and transaction IDs. Creation may book immediately. |
| `GET {V}/transaction-requests/{requestId}` | Authorized view with `can_see_transaction_requests`. Request must involve the account. | DOCUMENTED / UNTESTED. Read [individual status](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/v4_0_0/Http4s400.scala#L6778-L6798) and bind it to the original intent. |
| `POST {R}/{requestId}/challenge` | Same type and source, eligible assigned challenger, matching challenge ID and private answer. Respect attempt count, expiry and maker-checker requirements. | DOCUMENTED / UNTESTED. Swagger describes 201 and [handler](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/v4_0_0/Http4s400.scala#L3673-L3775) returns 202. Re-read status after an authorized response. Never log an answer. |
| `GET /transactions/{transactionId}/balancing-transaction` | [Owner access on either leg](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/util/newstyle/ViewNewStyle.scala#L185-L202). Inspect linked request and debit/credit transaction references. | DOCUMENTED / UNTESTED. Validate both intended accounts, separate leg IDs and independently readable history. |

[Creation authorization](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/util/APIUtil.scala#L3757-L3790) checks `can_add_transaction_request_to_any_account` or `can_add_transaction_request_to_beneficiary` with appropriate beneficiary restrictions. `can_add_transaction_request_to_own_account` alone is insufficient in this implementation. Do not substitute the administrative `CanCreateAnyTransactionRequest` role. Preserve [maker-checker separation](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/util/NewStyle.scala#L637-L685) and verify `can_answer_transaction_request_challenge` where required by challenge assignment. No forced bypass or guessed answer.

**Required server evidence for a future authorized test**

1. Record pre-operation balances and history for both dedicated accounts, authorized views, currency, fees and limits. Reserve one durable intent, immutable request and unique operation reference before sending once.
2. For `INITIATED` or `NEXT_CHALLENGE_PENDING`, inspect the actual assigned challenge. A required separate checker must be authorized. An immediate completion leaves challenge handling untested.
3. Treat pending, forwarded, missing, conflicting, timed-out or otherwise ambiguous responses as unresolved. Query by original identifiers. Never force a management status or issue a replacement payment to resolve uncertainty.
4. For `COMPLETED`, verify exactly one principal debit and corresponding credit, actual fees, both authoritative balances, matching details and unchanged protected resources. For rejection, verify no unintended postings. Retain unresolved state on any discrepancy. A receipt requires reconciled server evidence.

## 11. Funding and settlement protection

**Safe synthetic funding is blocked.** Only one dedicated Customer account with zero balance is established. A second dedicated destination, usable test funds and safe posting isolation have not been demonstrated. A zero-balance account creation cannot fund the test.

| Candidate | Permission and behavior | Assessment |
| --- | --- | --- |
| Provider-supported synthetic credit | Provider must identify a dedicated auditable source and confirm isolation, including failed posting legs. | Preferred investigation. No safe self-service source verified. Confirm balances and history before and after any separately approved funding. |
| `POST /banks/{bank}/management/historical/transactions` | Administrator needs `CanCreateHistoricalTransactionAtBank` at this bank. Distinct same-bank `from_account_id` and `to_account_id`, positive decimal value and currency, description, posted/completed timestamps, type and charge policy. Returns a transaction reference. | PERMISSION-BLOCKED by effective role denial. No submission. The [handler](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/v4_0_0/Http4s400.scala#L11183-L11235) moves funds between accounts. It does not supply a prefunded source or verify ordinary initiation. |
| Local adjustments or alternate balance records | Cannot establish a server booking or provide the missing source. | Exclude from financial acceptance. No local overdrafts, fabricated credits or fallback to Demo. |

The published mapped connector may substitute a settlement account if a debit or credit leg cannot be saved during [historical posting](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/bankconnectors/LocalMappedConnector.scala#L2398-L2485) or [ordinary payments](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/bankconnectors/LocalMappedConnector.scala#L2553-L2639). This is a source-level risk. There is no evidence a fallback occurred here. Obtain assurance that the dedicated route protects both system accounts even on failure **before** financial testing. Comparing them afterward alone cannot prevent a mutation. Preserve labels and configuration, never recreate the bank and never mutate shared public accounts.

## 12. Customers and cards

**Live v3.0.0 observations.** The developer reported the following results for the dedicated Customer. Dates, served versions and HTTP statuses for these list reads were not supplied. The effective card-creation denial is a separate permission result.

| Method and actor | Live classification | What it establishes |
| --- | --- | --- |
| Customer `GET /obp/v3.0.0/cards` | LIVE-VERIFIED · empty card collection | List access only. No populated identity, detail, ownership, masking or mutation proof. |
| Customer `GET /obp/v3.0.0/users/current/customers` | LIVE-VERIFIED · empty customer collection | No linked Customer record returned. Does not disprove the login, held account or existence of an unlinked record. |
| Administrator effective `CanCreateCardsForBank` check at `vaultroid.bank` | PERMISSION-BLOCKED | Card creation authority denied. No card POST result or Customer role change. |

### Newer documented contracts

The following v5.1.0 reference contracts have **no corresponding successful live execution evidence** here. Use the least bank-scoped permission where alternatives exist. The v3.0.0 results do not establish the newer contracts.

| Operation | Required context | Contract and next proof |
| --- | --- | --- |
| `GET /cards`, `GET /users/current/customers`, `GET /banks/{bank}/my/customers` | Authenticated user | Card or Customer collections. Establish bank membership, unique Customer linkage and safe masked display before use. |
| `POST /banks/{bank}/customers` | `CanCreateCustomer` | Synthetic Customer fields allow the bank to issue a Customer ID. Check existing records first. Bank Customer creation is distinct from self-registration. |
| `GET /banks/{bank}/user_customer_links/users/{userId}` | `CanGetUserCustomerLink` | Inspect bank-specific link identity and active state. |
| `POST /banks/{bank}/user_customer_links` | `CanCreateUserCustomerLink` | Explicit verified `user_id` and `customer_id` produce a link. Verify with a fresh Customer read. |
| `POST /banks/{bank}/customer-account-links` | `CanCreateCustomerAccountLink` | Separate [Customer-account relationship](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/v5_0_0/Http4s500.scala#L2163-L2196) using `customer_id`, `account_id` and `relationship_type`. Verify the returned link. The card handler does not establish that this route is mandatory. |
| `POST /management/banks/{bank}/cards` | `CanCreateCardsForBank` denied | POST UNTESTED. Requires valid account and Customer IDs, controlled synthetic card fields, dates, status and usage metadata. Verify the intended holder independently. Never retain full card or verification data. |
| `GET /management/banks/{bank}/cards/{cardId}` | `CanGetCardsForBank` | Privileged detail including linked account and status fields. No demonstrated Customer detail flow. |
| `PUT /management/banks/{bank}/cards/{cardId}` | Documentation lists `CanCreateCardsForBank`. Handler also checks `CanUpdateCardsForBank`. | Full update including `enabled`, card attributes and account/Customer links. Effective check combination unresolved. No safe conditional revision demonstrated. |
| `DELETE /management/banks/{bank}/cards/{cardId}` | `CanDeleteCardsForBank` | Destructive removal cannot represent a reversible freeze. |

[Customer creation](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/v5_0_0/Http4s500.scala#L1582-L1606), [user linkage](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/v4_0_0/Http4s400.scala#L1542-L1607) and [card issuance](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/v5_0_0/Http4s500.scala#L1900-L1980) are separate operations. The issuance handler checks existence of the account and Customer separately. Do not infer that they belong together.

**Safety decision.** The [legacy list model](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/v1_3_0/JSONFactory1_3_0.scala#L36-L57) exposes a card number and lacks a stable card ID. [Mapped selection](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/cards/MappedPhisicalCard.scala#L429-L465) matches account identifiers without equivalent bank and Customer checks. An empty result cannot demonstrate isolation. The [management update](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/v3_1_0/Http4s310.scala#L3865-L3931) can clear cancellation and hot-list flags while changing `enabled`. No dedicated safe Customer freeze/unfreeze operation was established. Require a proven, scoped, reversible transition with conflict detection and readback before enabling a control. Escalate the capability gap for a developer decision. Never expose management privileges to the app.

## 13. Payments

Payment implementation remains deferred through the required Android end-to-end milestone. All initiation, authorization, cancellation, status and settlement operations here are DOCUMENTED / UNTESTED for the dedicated Customer. The public listing of seven native types and two Berlin Group versions is discovery evidence only.

### Native contracts

Apply the [request and authorization rules](#10-transfer-requests-challenges-and-reconciliation) to `POST {R}`. Confirm product-specific permissions, source view, payable destination, amount, currency, charge and eligibility before initiation. Each request has its own identity and status.

| Product or route | Documented input and outcome | Unresolved dependency |
| --- | --- | --- |
| `ACCOUNT`, `ACCOUNT_OTP` | Bank/account destination and value. Response may contain challenge data or booked transaction links. | Type name alone does not establish an OTP method, delivery or approval. |
| `COUNTERPARTY`, `SEPA` | `to.counterparty_id` or `to.iban`, value, description and charge policy. Returns a transaction request. | Existing beneficiary, limits, matching view, routing and actual fee treatment. No evidence of external settlement. |
| `SIMPLE`, `SANDBOX_TAN`, `FREE_FORM` | SIMPLE includes recipient routing information. The other two have bank-level advertisements here. | Individual payload compatibility, authorization and safe destinations require verification before selection. |
| `POST /transaction-request-types/CARD/transaction-requests` | Separate card and recipient contract involving sensitive card authentication fields. | Absent from the seven advertised types. No safe Customer card path demonstrated. Do not collect card secrets to probe it. |
| `POST {V}/direct-debit`, `POST {V}/standing-order` | `can_create_direct_debit` or `can_create_standing_order`. User, Customer, counterparty and dates. Standing order adds amount and schedule. | [Mandate creation](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/v4_0_0/Http4s400.scala#L5875-L5950) does not prove recurring execution, cancellation or settlement. |

### Berlin Group payment initiation

The [v1.3 documentation](https://apisandbox.openbankproject.com/obp/v3.1.0/resource-docs/BGv1.3/obp) describes product variants. The pinned [initiation implementation](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/berlin/group/v1_3/Http4sBGv13PIS.scala#L535-L600) restricts the payment type to SEPA credit transfers and invokes the PISP access check. Verify actual client identification, certificate requirements, consent, payer identity, limits and IBAN routing. The [payer path](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/berlin/group/v1_3/Http4sBGv13PIS.scala#L415-L429) checks the `InitiatePaymentsBerlinGroup` view and `can_add_transaction_request_to_any_account`. Generic owner access does not establish those rights.

Let `{P}` denote `/berlin-group/v1.3/payments/sepa-credit-transfers`. Keep these identifiers and status codes separate from native OBP requests.

| Contract | Evidence to require |
| --- | --- |
| `POST {P}` | Debtor and creditor accounts, creditor name, instructed decimal amount and currency. Bind returned payment ID, transaction status and links to the original intent. |
| `GET {P}/{paymentId}`, `GET {P}/{paymentId}/status` | Check authorized payment details and transaction status. Funds availability may be omitted. It cannot prove booking. |
| `GET` or `POST {P}/{paymentId}/authorisations` | Discover authorizations or start the method specified by the provider. Verify eligible payer, selected method, authorization ID and next link. |
| `GET` or `PUT {P}/{paymentId}/authorisations/{authorisationId}` | Read or advance the specific strong customer authentication step. Separate authorization status from payment status. A simulated response cannot establish a real challenge flow. |
| `DELETE {P}/{paymentId}` and provider-directed `/cancellation-authorisations` subresources | Cancellation may require separate authorization. Verify final status and both booked histories. Never equate a cancellation request with reversal. |

The v1.3 implementation has [both real and simulated authorization branches](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/berlin/group/v1_3/Http4sBGv13PIS.scala#L885-L910). [Berlin Group v2 documentation](https://apisandbox.openbankproject.com/obp/v3.1.0/resource-docs/BGv2/obp) also lists payment operations. The pinned v2 handlers use [mock initiation and status](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/berlin/group/v2/Http4sBGv2PIS.scala#L64-L164) and [mock authorization responses](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/berlin/group/v2/Http4sBGv2PIS.scala#L216-L302). Exclude those responses from execution evidence. No general provider-wide conclusion follows.

## 14. Errors, rate limits and idempotency

| Source and context | Observed or documented behavior | Integration requirement |
| --- | --- | --- |
| Anonymous [GET /obp/v7.0.0/api/error-messages](https://apisandbox.openbankproject.com/obp/v7.0.0/api/error-messages), 2 January | LIVE-VERIFIED HTTP 200, error catalogue present. Served version unknown. | Catalogue entries describe possible errors. Associate actual status and sanitized code with the operation and actor. |
| Anonymous [GET /rate-limiting](https://apisandbox.openbankproject.com/obp/v5.1.0/rate-limiting), 2 January | LIVE-VERIFIED HTTP 401 / `OBP-20001`, requested v5.1.0, served v5.0.0. Limit, remaining and reset headers were all `-1`. | Authentication required in this context. Neither unlimited access nor disabled enforcement follows. |
| `GET /management/consumers/{consumerId}/consumer/rate-limits` | DOCUMENTED. `CanReadCallLimits` required. Consumer limit records and effective quotas unverified. | Avoid privileged diagnostics in the app. Real throttling behavior, applicable windows and response headers remain UNTESTED. |
| Mutating POST, PUT, PATCH and DELETE with `Idempotency-Key` | SOURCE-DOCUMENTED. Live coverage, retention, replay, failure and concurrency behavior UNTESTED. | Keep one immutable intent and original reference per logical write. Require independent status and reconciliation before another attempt. |

The [rate-limiting handler](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/v3_1_0/Http4s310.scala#L734-L746) describes anonymous access and supplies fixed service-availability metadata. The observed v5.1.0 anonymous request was denied. Neither the handler nor those headers establish actual [consumer limits](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/v5_1_0/Http4s510.scala#L3082-L3109).

The [error converter](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/util/http4s/ErrorResponseConverter.scala#L117-L128) commonly returns numeric `code` and a `message` containing an OBP code. Preserve the HTTP status independently. Extract only recognized codes, discard raw text and handle non-JSON, missing fields and unknown codes safely. The following categories inform mapping rather than declaring all variants observed.

| Signal | Interpretation and action |
| --- | --- |
| 401 or `OBP-20001` | Authentication problem. Check context and session lifetime. Do not replay financial requests after sign-in. |
| `OBP-20017`, `OBP-20022` | Distinguish the denied view from an action missing on a view. Historical HTTP 400 and the later 403 boundary show why status alone is insufficient. |
| `OBP-30001`, `OBP-30003`, `OBP-30018` | Check bank, resource and authorized scope. An inaccessible resource cannot establish global absence. |
| `OBP-40002`, `OBP-40003`, `OBP-40008` | Documented request authority, source-currency or nonpositive-amount failures. Never infer which grant is missing from a generic denial. |
| 409 or conflicting operation reference | Inspect original intent and any existing operation. Do not create a second request. |
| 429 | Inspect any valid retry guidance and `X-Rate-Limit-Limit`, `X-Rate-Limit-Remaining`, `X-Rate-Limit-Reset`. Bound read retries, honor cancellation and avoid account or consumer identifiers in diagnostics. |
| Timeout, connection loss, cancellation after send, malformed success or 5xx | Preserve an uncertain write and reconcile. A transport failure cannot prove that booking failed. |

The pinned [idempotency middleware](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/util/http4s/IdempotencyMiddleware.scala#L113-L269) uses an opt-in key, a 60-second lock, a 24-hour response cache and a body hash. [Scope construction](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/util/http4s/IdempotencyMiddleware.scala#L281-L338) depends on caller context, operation and path. Matching requests can replay a cached response with the [replay indicator](https://github.com/OpenBankProject/OBP-API/blob/aac5b10a10ea471fd3ac41fef4b2b728a1275c85/obp-api/src/main/scala/code/api/util/http4s/IdempotencyMiddleware.scala#L370-L378) `Idempotency-Replay` set to `true`. Concurrent or changed-body requests may produce 409. Responses below 500 can be cached, including failures. Coordination failure can allow execution, and 5xx responses are not cached through this path. These details do not guarantee exactly-once delivery. Never automatically retry an ambiguous write.

## 15. Decisions and verification still owed

| Dependency | Evidence still needed before the dependent implementation or acceptance |
| --- | --- |
| Secure registration and sign-in | Resolve issuer/client and audience configuration, standards-compliant keys, Android callback, identity binding, expiry, renewal, refresh protection, logout and revocation. Decide on a trusted backend only with explicit approval. Keep B11 partially verified and blocked, B12 not run, B13 unverified and B14 blocked. |
| Profile and own accounts | Demonstrate the complete Android registration → authentication → profile → owned accounts → server balances journey. Validate cross-user isolation, view spelling and semantics, expiry and stale responses. External test access alone cannot establish this. |
| External tooling | Resolve the V3 identity discrepancy and review any persistent diagnostic access without relaxing matching or bypassing ACLs. Confirm credential rotation separately. Keep external tooling outside the application. |
| History and financial operations | Establish nonempty dedicated pagination and details, safe funding and settlement isolation, eligible destination, exact transfer authority, successful challenges where required, status, fees, duplicate handling and reconciliation. Verify uncertain outcomes, throttling and idempotency through separately approved tests. |
| Customer and card lifecycle | Verify Customer provisioning or an existing linked record, user linkage, safe card provisioning, scoped details and secure freeze/unfreeze. No privilege expansion or administrative substitution by default. |
| Payments and release | Require real authorization, server execution, failure handling and reconciliation. Follow the [approved milestone order](engineering-direction.md#mandatory-sequence-after-issue-51). No payment feature or product scope change is authorized by discovery. |

These are open **integration requirements**. The audit can record them as blockers under [Issue #53](https://github.com/harunnorhan/Vaultroid/issues/53). The next deliverable is a separately approved integration architecture and roadmap. Any future live procedure requires its own authorization. Provisioning, role changes and financial writes require explicit developer approval. Keep [architecture decisions](architecture-audit.md#11-component-decisions) and the [historical bank record](obp-sandbox-bank-validation.md) traceable.
