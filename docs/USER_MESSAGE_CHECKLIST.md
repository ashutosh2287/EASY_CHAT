# User message checklist (Stage 4)

Every failure shown by the app must come from `strings.xml`. Raw Firebase error codes/messages are logged only; they never appear in a toast or `TextInputLayout` error.

## Phone entry

| Case | User message |
|---|---|
| Invalid full number | `invalid_phone_number` |
| Network / quota failures | None here; sending starts the OTP screen, which owns those errors. |

## OTP send / resend

| Firebase signal | User message |
|---|---|
| `app-not-authorized` / 17028 | `otp_error_app_not_authorized` |
| `operation-not-allowed` / 17006 | `otp_error_operation_not_allowed` |
| `invalid-phone-number` | `otp_error_invalid_phone` |
| `quota-exceeded` | `otp_error_quota` |
| `too-many-attempts` | `otp_error_too_many_attempts` |
| `too-many-requests` | `otp_error_too_many_requests` |
| `network-error` / `unavailable` / offline | `otp_error_network` |
| reCAPTCHA / App Check failure | `otp_error_recaptcha` |
| Auto-retrieval timeout | `otp_error_expired_code` |
| Anything else | `otp_error_failed` |

Mapping lives in `OtpErrorMessages.verification(...)` and is covered by `OtpErrorMessagesTest`.

## OTP verify

| Firebase signal | User message |
|---|---|
| `invalid-verification-code` / invalid credentials | `otp_error_invalid_code` |
| `code-expired` | `otp_error_expired_code` |
| `session-expired` / `invalid-verification-id` / missing session | `otp_error_invalid_session` |
| `credential-already-in-use` | `otp_error_code_used` |
| `too-many-requests` | `otp_error_too_many_requests` |
| `network-error` / `unavailable` | `otp_error_network` |
| Anything else | `otp_error_verification_failed` |

Mapping lives in `OtpErrorMessages.signIn(...)` and is covered by `OtpErrorMessagesTest`.

## Local validation

| Case | User message |
|---|---|
| Empty OTP | `error_enter_otp` |
| OTP not 6 digits | `error_otp_length` |
| Username shorter than 3 chars | `username_min_length` |
| No signed-in user | `please_sign_in_again` |

## Account deletion

| Case | User message |
|---|---|
| Login older than 5 minutes | `delete_account_recent_login` + sign-in-again action |
| Network / unavailable | `delete_account_network` |
| Server failure | `delete_account_failed` |
| Success | `delete_account_success` |

Mapping lives in `DeleteAccountErrors.forCode(...)` and is covered by `DeleteAccountErrorsTest`.

## Manual device check

1. Enter an invalid phone number → inline `invalid_phone_number`, no toast.
2. Use an unauthorised build/SHA → `otp_error_app_not_authorized`, not a Firebase code.
3. Request OTP twice quickly / hit rate limit → `otp_error_too_many_requests`.
4. Go offline before requesting OTP → `otp_error_network`.
5. Enter a wrong 6-digit code → `otp_error_invalid_code`.
6. Wait for expiry → `otp_error_expired_code`.
7. Reuse a consumed code → `otp_error_code_used`.
8. Delete account with an old session → recent-login dialog; after fresh sign-in, deletion succeeds.
