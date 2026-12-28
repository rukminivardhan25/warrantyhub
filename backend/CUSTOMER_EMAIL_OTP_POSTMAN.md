# Customer Email OTP and Password Authentication (Postman)

Customer registration now uses email OTP verification followed by password
creation. Customer login uses email and password. These public endpoints do not
require a JWT; customer JWTs are issued only after a successful login.

The OTP is an eight-digit code sent through the existing Gmail mail service.
It expires in five minutes, is stored only as an HMAC, and is limited to five
incorrect attempts. A resend is available after 60 seconds and replaces the
previous code. No customer OTP is sent by SMS.

## 1. Initiate customer registration

- **Method:** `POST`
- **URL:** `http://localhost:8080/api/customer/register/request-otp`
- **Headers:** `Content-Type: application/json`
- **Authorization:** None
- **Body:**

```json
{
  "fullName": "Ananya Rao",
  "email": "ananya@example.com",
  "mobileNumber": "+91 9876543210",
  "houseNumber": "12",
  "street": "Lake Road",
  "city": "Hyderabad",
  "state": "Telangana",
  "pinCode": "500001",
  "country": "India"
}
```

Email and mobile number are required. The mobile number is normalized to its
10-digit national form before it is stored. The initiation response is
`202 Accepted`; it contains the registration ID, not the OTP:

```json
{
  "message": "A verification code was sent to your email address.",
  "registrationRequestId": "c01e44fb-7bea-49af-a529-ae0c72773e40"
}
```

Read the code from the customer's email. No customer account is created yet.
The email must be unique, and the mobile number must not already belong to a
customer.

## 2. Verify the registration email OTP

- **Method:** `POST`
- **URL:** `http://localhost:8080/api/customer/register/verify-otp`
- **Headers:** `Content-Type: application/json`
- **Authorization:** None
- **Body:**

```json
{
  "registrationRequestId": "c01e44fb-7bea-49af-a529-ae0c72773e40",
  "otp": "12345678"
}
```

Expected: `200 OK`. Verification marks the pending registration as verified;
it does not create a customer or issue a JWT.

```json
{
  "message": "Email verified. Complete registration by setting a password."
}
```

An incorrect, expired, locked, unknown, or already-used OTP returns
`400 Bad Request`:

```json
{
  "message": "The OTP or challenge is invalid, expired, or locked."
}
```

After five incorrect codes, that email challenge is locked for one hour.

## 3. Resend the registration OTP

- **Method:** `POST`
- **URL:** `http://localhost:8080/api/customer/register/resend-otp`
- **Headers:** `Content-Type: application/json`
- **Authorization:** None
- **Body:**

```json
{
  "registrationRequestId": "c01e44fb-7bea-49af-a529-ae0c72773e40"
}
```

Wait at least 60 seconds after the last email. Expected: `200 OK`; the new
code replaces the previous one:

```json
{
  "message": "A new verification code was sent to your email address.",
  "registrationRequestId": "c01e44fb-7bea-49af-a529-ae0c72773e40"
}
```

Resending before the cooldown returns `429 Too Many Requests`. Expired,
verified, locked, or completed challenges cannot be resent.

## 4. Set a password and complete registration

- **Method:** `POST`
- **URL:** `http://localhost:8080/api/customer/register/complete`
- **Headers:** `Content-Type: application/json`
- **Authorization:** None
- **Body:**

```json
{
  "registrationRequestId": "c01e44fb-7bea-49af-a529-ae0c72773e40",
  "password": "CustomerPassword@123",
  "confirmPassword": "CustomerPassword@123"
}
```

The password policy matches company registration: 10–72 characters, with at
least one uppercase letter, lowercase letter, digit, and special character.
Expected: `200 OK` with the customer profile. No JWT is issued during
registration.

```json
{
  "customerId": 15,
  "fullName": "Ananya Rao",
  "mobileNumber": "9876543210",
  "email": "ananya@example.com",
  "houseNumber": "12",
  "street": "Lake Road",
  "city": "Hyderabad",
  "state": "Telangana",
  "pinCode": "500001",
  "country": "India",
  "createdAt": "2026-12-16T13:00:00",
  "message": "Customer registered successfully."
}
```

Completion before OTP verification, repeated completion, or duplicate account
creation is rejected. Password mismatch and weak passwords return
`400 Bad Request`.

## 5. Log in using email and password

- **Method:** `POST`
- **URL:** `http://localhost:8080/api/customer/login`
- **Headers:** `Content-Type: application/json`
- **Authorization:** None
- **Body:**

```json
{
  "email": "ananya@example.com",
  "password": "CustomerPassword@123"
}
```

Expected: `200 OK`. Save `token` as `customerToken` in the Postman environment:

```json
{
  "token": "<customer JWT>",
  "tokenType": "Bearer",
  "expiresIn": 3600,
  "customerId": 15,
  "fullName": "Ananya Rao",
  "mobileNumber": "9876543210",
  "email": "ananya@example.com"
}
```

An incorrect email/password combination returns `401 Unauthorized` with the
same generic message:

```json
{
  "message": "Invalid email or password."
}
```

## 6. Call a protected endpoint with the customer JWT

- **Method:** `GET`
- **URL:** `http://localhost:8080/api/product-categories`
- **Headers:** `Authorization: Bearer {{customerToken}}`
- **Body:** None

Expected: `200 OK` with the active product category list. A missing, invalid,
or expired token is rejected. Company-only APIs continue to require a COMPANY
JWT.

## Existing customer password setup

The customer table previously had no password column, so existing SMS-era
customer accounts have no password to migrate. V7 preserves those customer
rows and leaves `password_hash` null until the account owner sets a password
through this separate email-OTP flow. It does not create another customer.

### Request setup OTP

- **Method:** `POST`
- **URL:** `http://localhost:8080/api/customer/password/setup/request-otp`
- **Headers:** `Content-Type: application/json`
- **Body:**

```json
{
  "email": "existing-customer@example.com"
}
```

Expected: `202 Accepted` with a generic response and an opaque `challengeId`:

```json
{
  "message": "If this customer account needs a password, setup instructions will be sent.",
  "challengeId": "6f3a5db7-9be2-4c3f-a2ef-5ae1f8493ac1"
}
```

The response shape is the same for unknown email addresses; an unknown email
receives a random unusable challenge ID and no email. For a legacy account,
read the OTP from Gmail.

### Verify and complete setup

Verify:

- **Method:** `POST`
- **URL:** `http://localhost:8080/api/customer/password/setup/verify-otp`
- **Body:**

```json
{
  "challengeId": "6f3a5db7-9be2-4c3f-a2ef-5ae1f8493ac1",
  "otp": "12345678"
}
```

Complete:

- **Method:** `POST`
- **URL:** `http://localhost:8080/api/customer/password/setup/complete`
- **Body:**

```json
{
  "challengeId": "6f3a5db7-9be2-4c3f-a2ef-5ae1f8493ac1",
  "password": "CustomerPassword@123",
  "confirmPassword": "CustomerPassword@123"
}
```

Both requests use `Content-Type: application/json` and require no JWT.
Password setup completion returns a success message but does not issue a JWT;
the customer must then sign in through `/api/customer/login`. The setup OTP
resend endpoint is
`POST /api/customer/password/setup/resend-otp` with
`{"challengeId":"<challenge ID>"}` and obeys the same cooldown and rate limits.

## Error and security notes

| Case | Expected result |
|---|---|
| Missing email/mobile or malformed email/mobile | `400 Bad Request`; no registration is created |
| Registered email or mobile number | `409 Conflict` |
| Invalid/expired/reused OTP or unverified registration completion | `400 Bad Request` |
| Five incorrect OTP attempts | Challenge locked for one hour |
| Resend before 60 seconds | `429 Too Many Requests` |
| Password mismatch or password policy failure | `400 Bad Request` |
| Unknown customer login or incorrect password | `401 Unauthorized` |
| Email OTP rate limit exceeded | `429 Too Many Requests` |

Plaintext OTPs and passwords are never stored or logged. OTP challenges store
only an HMAC, and passwords are stored as BCrypt hashes. V7 invalidates
outstanding mobile-SMS challenges while preserving customer and pending
registration records. V1–V6 are unchanged.
