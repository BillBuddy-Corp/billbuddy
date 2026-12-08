# Authentication and authorization

BillBuddy does not handle passwords. [Keycloak](https://www.keycloak.org) signs users in and issues tokens, and the backend is an OAuth 2.0 resource server that checks them. Signup, login, logout, email verification, password reset, password change, email change and session management are Keycloak features, so this API has no endpoints for them.

Background and the reasons for the change: [`docs/keycloak-migration.md`](../../../docs/keycloak-migration.md).

## Signing in

The app uses the Authorization Code flow with PKCE (`S256`). Its client, `billbuddy-mobile`, is public (no client secret), with redirect URI `billbuddy://auth`, plus `exp://` addresses for Expo Go during development. The password and implicit grants are switched off, and Keycloak's built-in `admin-cli` client, which would accept passwords, is disabled in this realm.

| Endpoint | Address |
|---|---|
| Discovery | `{keycloak}/realms/billbuddy/.well-known/openid-configuration` |
| Authorize | `{keycloak}/realms/billbuddy/protocol/openid-connect/auth` |
| Token and refresh | `{keycloak}/realms/billbuddy/protocol/openid-connect/token` |
| Logout | `{keycloak}/realms/billbuddy/protocol/openid-connect/logout` |

Realm settings (`infra/keycloak/realms/billbuddy-realm.json`): access tokens last 15 minutes; refresh tokens are single use and rotate; a session ends after 7 days idle or 30 days in total; email must be verified; passwords need at least 8 characters; repeated wrong passwords lock the account temporarily.

## Managing the account

Users do this on Keycloak's own account page, `{keycloak}/realms/billbuddy/account`: name, email, password and signed-in devices. A new email takes effect only after it is confirmed from that inbox, and the BillBuddy user follows it on the next request. A forgotten password is reset from the login page. The app does not link to the account page yet.

Registration sends a verification link. If the link opens in a different browser from the one that started registration (usual on a phone, where the mail app opens its own), Keycloak finishes the account there but cannot send the user back to the app. They close the sign-in sheet and tap **Log in**.

## What the API checks

Every request needs `Authorization: Bearer <accessToken>`. Spring Security rejects the request with `401` and a `WWW-Authenticate: Bearer` header unless all of these hold:

1. The signature verifies against Keycloak's public keys (RS256, fetched from the JWKS address).
2. `iss` is the BillBuddy realm.
3. `aud` contains `billbuddy-api`.
4. The token has not expired.
5. `email_verified` is `true`.

So an ID token or a refresh token cannot be used as an access token.

| Setting | Environment variable |
|---|---|
| Expected issuer (public address of the realm) | `KEYCLOAK_ISSUER_URI` |
| Where to fetch signing keys (can be an internal address) | `KEYCLOAK_JWK_SET_URI` |
| Expected audience, default `billbuddy-api` | `KEYCLOAK_AUDIENCE` |

## From Keycloak account to BillBuddy user

BillBuddy keeps its own `users` row, which owns groups, expenses and balances. On each request the token's `sub` claim is mapped to it (`UserProvisioningService`):

1. A row with this `keycloak_subject` exists: use it. If the email changed in Keycloak, copy it over.
2. Otherwise a row with this email exists and is not linked yet: link it. This is how accounts created before Keycloak keep their data. It is safe only because the email is verified.
3. Otherwise create a new row.

A row that is already linked to a different Keycloak account is never reassigned. So if a Keycloak account is deleted and registered again, or Keycloak's database is lost while BillBuddy's is kept, the request gets `401` until someone clears `keycloak_subject` on that row.

## Authorization

- **Roles (RBAC):** the Keycloak realm role `admin` becomes `ROLE_ADMIN`, required for `/api/v1/admin/**`.
- **Membership and ownership:** checked in the service layer against the data. Being a platform admin does not open other people's groups.
- **Roles inside a group:** each group member is `ADMIN` or `MEMBER`, stored by BillBuddy.

| Endpoint | Needs | Returns |
|---|---|---|
| `GET /api/v1/admin/users` | `admin` role | newest 100 users |
| `GET /api/v1/admin/stats` | `admin` role | totals |

## Mobile number verification

Phone numbers are application data, so this stays in BillBuddy. A number is added or changed with `PUT /users/me` (see `storage.md`), which sends a 6-digit code and marks the number unverified. No SMS provider is connected yet: the code is written to the log.

### `POST /users/me/mobile/verify`

```json
{ "code": "123456" }
```

`200 OK`

```json
{ "message": "Mobile number verified" }
```

Fails with `400 INVALID_OTP` if the code is wrong, expired, already used, or the attempts are used up.

### `POST /users/me/mobile/verify/resend`

Sends a new code and cancels the previous one. Returns `200` with `"Verification code sent"`, or `"Mobile number already verified"`. Fails with `400 MOBILE_NUMBER_NOT_SET` if the account has no number.

## Checking it end to end

With the development stack running:

```bash
python3 scripts/auth_check.py
```

It signs in the way a client does and checks what each caller may and may not do. It creates demo users, so run it against local environments only.
