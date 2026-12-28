# Company Password Reset: Postman Guide

The flow uses three endpoints. No JWT is required. The OTP is delivered to the
company email address and is never returned by the API. Keep the reset token
from the successful OTP-verification response private; it is a one-time
credential.

## Preconditions

- Start WarrantyHub with the existing MariaDB, Gmail SMTP, JWT, and OTP HMAC
  configuration.
- Apply Flyway migration `V5__create_company_password_reset_challenges.sql`.
  Hibernate remains configured with `ddl-auto=validate`.
- Use a registered company email account that can receive mail.
- Set Postman request header `Content-Type: application/json`.
- No `Authorization` or `X-Client-Id` header is needed for these endpoints.

The password-reset request limit is configurable through
`warrantyhub.password-reset.email-limit` (default 3) and
`warrantyhub.password-reset.ip-limit` (default 10) per
`warrantyhub.password-reset.rate-window-minutes` (default 15). These limits
use persistent buckets separate from company registration.

## 1. Request a reset OTP

**Method:** `POST`  
**URL:** `http://localhost:8080/api/companies/forgot-password`

```json
{
  "email": "company@example.com"
}
```

**Expected response:** `202 Accepted`

```json
{
  "message": "If an account exists for this email, password reset instructions will be sent.",
  "resetRequestId": "a9b39a8b-b001-4f2e-90e6-cf685ef1d1b3"
}
```

The same message, status, and response shape are returned for unknown email
addresses. The unknown-email ID is random and cannot be used to reset a
password. For a registered email, retrieve the 8-digit OTP from the configured
mailbox. The OTP expires in 5 minutes. Do not expect it in application logs or
the API response.

## 2. Verify the OTP

**Method:** `POST`  
**URL:** `http://localhost:8080/api/companies/forgot-password/verify-otp`

```json
{
  "resetRequestId": "a9b39a8b-b001-4f2e-90e6-cf685ef1d1b3",
  "otp": "12345678"
}
```

**Expected response:** `200 OK`

```json
{
  "verified": true,
  "message": "OTP verified. Use the reset token to set a new password.",
  "resetToken": "a9b39a8b-b001-4f2e-90e6-cf685ef1d1b3.<opaque-random-secret>"
}
```

Save `resetToken` for the next request. It expires in 10 minutes and is
single-use. Incorrect, expired, unknown, and locked challenges return the same
generic `400 Bad Request` response so the reset ID cannot be used to discover
whether an account exists. The fifth incorrect attempt locks that challenge
for one hour; a correct OTP submitted during that period is also rejected.

## 3. Set the new password

**Method:** `POST`  
**URL:** `http://localhost:8080/api/companies/reset-password`

```json
{
  "resetToken": "{{resetToken}}",
  "newPassword": "NewPassword@123",
  "confirmPassword": "NewPassword@123"
}
```

The password must contain at least 10 characters, one uppercase letter, one
lowercase letter, one digit, and one special character. The API hashes it with
the existing BCrypt encoder.

**Expected response:** `200 OK`

```json
{
  "message": "Password reset successfully. Log in using your new password."
}
```

The operation does not log the company in. Existing company JWTs are invalidated
when the password changes; sign in again to get a new token. A confirmation
email is sent after the database transaction commits.

## 4. Log in with the new password

**Method:** `POST`  
**URL:** `http://localhost:8080/api/companies/login`

```json
{
  "email": "company@example.com",
  "password": "NewPassword@123"
}
```

**Expected response:** `200 OK`, containing a new bearer token and company
details. The old password should return `401 Unauthorized` with
`"Invalid email or password"`.

## Scenario checks

Run these checks using a fresh reset request when noted. Respect the request
rate limits above.

| Scenario | Request / action | Expected result |
|---|---|---|
| Valid reset request | Submit a registered company email to `/forgot-password` | `202`; generic message and reset ID; OTP arrives by email |
| Invalid email | Submit `"email": "not-an-email"` | `400`; validation error; no email |
| Correct OTP | Verify the latest emailed code | `200`; `verified: true` and a reset token |
| Incorrect OTP | Submit a different 8-digit code | `400`; `verified: false`; no reset token |
| Expired OTP | Wait over 5 minutes, then verify | `400`; invalid/expired request |
| Resend before cooldown | Call `/forgot-password/resend-otp` within 1 minute | Generic `202` response; no new email until cooldown passes |
| Resend after cooldown | Wait at least 1 minute, then resend | `202`; same reset ID; a new OTP arrives |
| Previous OTP after resend | Verify using the OTP sent before the resend | `400`; it is no longer valid |
| Five incorrect attempts | Submit five incorrect OTPs against one reset ID, then try the correct OTP | Every error response is generic `400`; after attempt five the correct OTP is rejected for the 1-hour lock |
| Resend while locked | Resend against the locked challenge | Generic `202` response; no OTP is sent |
| Password mismatch | Submit different `newPassword` and `confirmPassword` values | `400`; password confirmation error |
| Weak password | Submit a password missing a required character class or shorter than 10 | `400`; password-policy error |
| Expired reset token | Verify OTP, wait over 10 minutes, then reset | `400`; invalid/expired request |
| Reuse reset token | Complete reset, then submit that token again | `400`; invalid/expired request |
| Reset without OTP verification | Submit a made-up token or an ID with a random secret | `400`; no password update |
| Unknown email | Request reset for an unregistered address | `202`; generic message and random unusable ID; no email |
| Existing vs unknown email | Compare the first response for each address | Both return `202` and the same message/shape; neither discloses account existence |
| Old password | After successful reset, log in with the former password | `401 Unauthorized` |
| New password | After successful reset, log in with the new password | `200 OK`; fresh JWT returned |
| Outstanding token invalidation | Create two verified reset tokens, reset with one, then use the other | Second token returns `400`; it cannot be reused |

An unsuccessful OTP verification uses this response shape:

```json
{
  "verified": false,
  "message": "The reset request is invalid or expired.",
  "resetToken": null
}
```

Password/token validation errors use this shape:

```json
{
  "message": "The reset request is invalid or expired."
}
```

Do not include OTPs, reset tokens, passwords, SMTP credentials, or the JWT in
Postman screenshots or shared logs.
