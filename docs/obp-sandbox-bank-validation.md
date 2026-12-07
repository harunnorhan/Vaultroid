# OBP sandbox bank validation

On December 7, 2026, the developer provisioned and verified Vaultroid's dedicated Open Bank Project (OBP) sandbox bank using the authenticated API Explorer. The live API observations and provider confirmation come from the developer. Codex checked the repository and document locally and reviewed the public permission reference.

## Bank configuration

| Field | Verified value |
| --- | --- |
| API base URL | `https://apisandbox.openbankproject.com` |
| API version | `v5.1.0` |
| Bank ID | `vaultroid.bank` |
| Bank code | `Vaultroid` |
| Full name | `Vaultroid Digital Bank` |
| Logo and website | Both `null` |
| BIC routing address | Empty |
| OBP routing address | `vaultroid.bank` |
| Attributes | Empty |

OBP support confirmed that bank IDs are unique within an instance and duplicate claims are rejected.

## API observations

| Operation | Developer-observed result |
| --- | --- |
| `GET /obp/v5.1.0/users/current` | The authenticated API Explorer response matched the developer's portal identity and showed the entitlement scopes below. |
| `GET /obp/v5.1.0/banks/vaultroid.bank` before creation | HTTP `404` with OBP error `OBP-30001`. |
| `POST /obp/v5.1.0/banks` | The developer submitted the request manually. The original response was unavailable. A second request reportedly returned HTTP `400` because the bank already existed. |
| `GET /obp/v5.1.0/banks/vaultroid.bank` after creation | Returned the bank fields listed above. |

The developer provided this sanitized bank creation request body.

```json
{
  "id": "vaultroid.bank",
  "bank_code": "Vaultroid",
  "full_name": "Vaultroid Digital Bank"
}
```

## Entitlements and future account provisioning

| Verified entitlement | Scope |
| --- | --- |
| `CanCreateBank` | System-wide |
| `CanCreateEntitlementAtOneBank` | `vaultroid.bank` |
| `CanReadDynamicResourceDocsAtOneBank` | `vaultroid.bank` |

Provisioning bank accounts for users will require `CanCreateAccount` scoped to `vaultroid.bank`. The grant remains unverified, and account creation was outside this validation. [OBP permission reference](https://open-bank-project.readthedocs.io/en/latest/api.html), [OBP role declaration](https://github.com/OpenBankProject/OBP-API/blob/2325cc59e28b68726fcf56ce531f70087438e80b/obp-api/src/main/scala/code/api/util/ApiRole.scala#L224-L225)

## Settlement accounts

The **Get Settlement accounts at Bank** operation returned both OBP system accounts for `vaultroid.bank`.

| Account | Currency | Balance |
| --- | --- | ---: |
| `OBP-INCOMING-SETTLEMENT-ACCOUNT` | EUR | `0.00` |
| `OBP-OUTGOING-SETTLEMENT-ACCOUNT` | EUR | `0.00` |

Both carry the label `Settlement account: Do not delete!`. Preserve both accounts and their configuration.

## Authentication limits and environment isolation

The developer's DirectLogin attempt returned HTTP `401`. Authentication through API Explorer succeeded. Vaultroid's application authentication integration, including OAuth2 and PKCE, remains unvalidated. User account provisioning and money transfers also remain unvalidated.

- **Demo** must use simulated operations and synthetic data. It must never call the sandbox.
- **Sandbox** must use explicit OBP sandbox and `vaultroid.bank` configuration with synthetic data, surface configuration and connectivity failures, and never fall back to Demo. Preserve shared public sandbox accounts. [Vaultroid engineering instructions](../AGENTS.md)
