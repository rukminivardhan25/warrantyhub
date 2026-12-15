# Company registration with email OTP

The registration flow has three stages. `X-Client-Id` is required on all
three requests and must be the same for a challenge. It is a testing/client
identifier, not authentication.

## Configure the backend

The backend sends mail through Gmail SMTP. Enable 2-Step Verification on the
Gmail account, create an App Password in the Google Account security settings,
and use that App Password (not the Gmail account password).

Set these environment variables in the same PowerShell window used to start
the backend:

```powershell
$env:GMAIL_SMTP_USERNAME = "your-gmail-address@gmail.com"
$env:GMAIL_SMTP_PASSWORD = "your-16-character-gmail-app-password"

$bytes = New-Object byte[] 32
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($bytes)
$env:OTP_HMAC_SECRET = [Convert]::ToBase64String($bytes)
$rng.Dispose()
```

Keep the generated `OTP_HMAC_SECRET` stable across restarts and application
instances. Do not commit these values. The existing database and JWT settings
in `application.properties` are unchanged.

The default initiation/resend limits are 3 OTP sends per email and 10 per IP
address in a 15-minute window. These can be overridden with
`warrantyhub.registration.email-limit`,
`warrantyhub.registration.ip-limit`, and
`warrantyhub.registration.rate-window-minutes`.

## 1. Initiate registration

**POST** `http://localhost:8080/api/companies/register`

Headers:

```text
Content-Type: application/json
X-Client-Id: device-a
```

Example body (no password is accepted at this stage):

```json
{
  "companyName": "Example Company",
  "email": "owner@example.com",
  "contactNumber": "5551234567"
}
```

Success is `202 Accepted`:

```json
{
  "message": "Registration challenge created.",
  "registrationId": "f40b2ef0-78bf-4f4f-9f62-2bdc8b3c23a3",
  "instructions": "Check your email for the 8-digit verification code."
}
```

The OTP is sent only to email and is never returned by the API. Email is
trimmed and lowercased. An already registered company email returns `409`.
Invalid fields return `400`; email/IP send limits return `429`.

## 2. Verify OTP

**POST** `http://localhost:8080/api/companies/register/verify-otp`

Headers: `Content-Type: application/json`, `X-Client-Id: device-a`

```json
{
  "registrationId": "f40b2ef0-78bf-4f4f-9f62-2bdc8b3c23a3",
  "otp": "01234567"
}
```

Correct OTP returns `200 OK`:

```json
{
  "verified": true,
  "locked": false,
  "message": "Email verified. Set a password to complete registration."
}
```

At this stage the email is verified, but no row has been inserted into
`companies`. An incorrect or expired OTP returns `400`. The fifth incorrect
attempt returns `423 Locked`; verification and resend are rejected for one
hour. A lock is scoped to the registration challenge. After the lock expires,
the attempt counter is cleared; resending alone does not clear it.

To check expiry, wait more than 60 seconds after the most recent send and
submit that code; expect `400` with an expired-code message.

## 3. Complete registration

**POST** `http://localhost:8080/api/companies/register/complete`

Headers: `Content-Type: application/json`, `X-Client-Id: device-a`

```json
{
  "registrationId": "f40b2ef0-78bf-4f4f-9f62-2bdc8b3c23a3",
  "password": "StrongPass1!",
  "confirmPassword": "StrongPass1!"
}
```

Success returns `201 Created` with the company registration response. Passwords
must be at least 10 characters and contain uppercase, lowercase, a digit, and
a special character. Password confirmation must match. A company is created
only after this step; login remains at
`POST http://localhost:8080/api/companies/login`.

Example success response:

```json
{
  "companyId": 12,
  "companyName": "Example Company",
  "email": "owner@example.com",
  "contactNumber": "5551234567",
  "message": "Company registration completed successfully"
}
```

Unverified challenges return `409`; mismatched/invalid passwords return `400`.
A duplicate company email returns `409`. Repeating completion for a completed
challenge cannot create another company.

## Resend OTP

**POST** `http://localhost:8080/api/companies/register/resend-otp`

Headers: `Content-Type: application/json`, `X-Client-Id: device-a`

```json
{
  "registrationId": "f40b2ef0-78bf-4f4f-9f62-2bdc8b3c23a3"
}
```

Resend is unavailable for the first 60 seconds after a send (`429`), then
sends a new code. The previous OTP is invalidated, and failed attempts are
preserved. A resend during a one-hour lock returns `423`.

Success response (`200 OK`):

```json
{
  "message": "A new verification code was sent.",
  "registrationId": "f40b2ef0-78bf-4f4f-9f62-2bdc8b3c23a3",
  "instructions": "Use the newest 8-digit code in your email."
}
```

## Postman checks

- Submit invalid email or blank company name: expect `400`.
- Submit an email already in `companies`: expect `409`.
- Verify with the code from the actual email, then check `companies`: it should
  still have no row for the pending email.
- Complete with a weak or mismatched password: expect `400` and no company row.
- Complete with a valid matching password: expect `201` and one company row.
- Verify with an incorrect code five times: expect `423` on the fifth attempt;
  resend is also rejected during the lock.
- Initiate twice with the same email using different `X-Client-Id` values:
  separate pending challenges are allowed, subject to email/IP rate limits.
- Resend after the cooldown; verify that the previous code fails and the
  newest email code succeeds.
- Call completion twice: the second call must not create another company.
