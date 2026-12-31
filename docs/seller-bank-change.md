# Seller bank changes

An active, KYC-approved shop owner submits a change with a valid `X-MFA-Step-Up` token. The current account remains active while the request is pending. A system-scoped `FINANCE_OPS` reviewer uses MFA, independently checks the full account and holder against bank evidence, and records an evidence reference before approval. The requester cannot review their own request. Rejection leaves the current account unchanged.

## API

| Method | Path | Access |
| --- | --- | --- |
| POST | `/api/v1/seller/bank-change-requests` | Shop owner + MFA |
| GET | `/api/v1/seller/bank-change-requests/latest` | Shop owner |
| GET | `/api/v1/admin/seller-bank-change-requests?page=0&size=20` | FINANCE_OPS |
| POST | `/api/v1/admin/shops/{shopId}/bank-change-requests/{requestId}/details` | FINANCE_OPS + MFA, audited, no-store |
| POST | `/api/v1/admin/shops/{shopId}/bank-change-requests/{requestId}/review` | FINANCE_OPS + MFA |

The submission uses the existing onboarding bank fields `bank_code`, `bank_name`, `account_name`, `account_number`, `confirm_account_name`. Review accepts `approved`, `account_verified` and `evidence_reference`. Approval requires `account_verified: true` and a reference to independently checked evidence. Never put account numbers or sensitive evidence in the reference, logs, or notifications.

Obtain the step-up token through the existing MFA challenge and verification flow. The details endpoint returns the full number only to the authorized reviewer after step-up. Use HTTPS and prevent request/response body logging at the gateway.

## Deployment

Set `AUTH_BANK_ENCRYPTION_KEY_BASE64` to a distinct, persistent 32-byte base64 key for the local crypto adapter. Keep it stable across restarts and store it in the deployment secret manager. Production needs a `BankAccountCryptoPort` implementation backed by managed keys, including decryption and key rotation support. The local adapter is disabled in the `prod` profile.

Apply Auth migration V028 and Notification migration 1750000000011. Deploy notification support before enabling the new flow. Email is sent through the outbox to the owner's verified email address. Gateway routes and frontend screens must be configured for the new endpoints.
