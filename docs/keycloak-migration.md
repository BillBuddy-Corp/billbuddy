# Moving BillBuddy from home-grown login to Keycloak

## Why

The backend stored password hashes, signed its own JWTs and ran its own refresh, verification and reset flows. That is security code to maintain that a standard identity server already provides, and a review found a flaw in it: a refresh token was accepted as an access token (fixed separately on `fix/auth-token-type`). Keycloak now signs users in, the backend only validates tokens, and the app uses Authorization Code with PKCE.

## Before and after

| | Before (`main`) | After (this branch) |
|---|---|---|
| Who checks the password | The backend (BCrypt) | Keycloak, on its own page |
| Does the app see the password | Yes | No |
| Who signs tokens | The backend, with one shared HMAC secret | Keycloak, with a private key (RS256) |
| How the backend verifies | A hand-written filter | Spring Security resource server: signature, issuer, audience, expiry |
| Signup, reset, email verification | Own code, tables and screens | Keycloak |
| Platform roles | None (only roles inside a group) | `admin` realm role |
| Google sign-in | Backend endpoint only; the app button did nothing | Removed. Keycloak can add Google as an identity provider by configuration |
| Size | 69 endpoints, 512 tests, 25 screens | 57 endpoints, 422 tests, 21 screens |

The lower numbers are the point: the removed endpoints, tests and screens were login code that is now Keycloak's job. In the backend's main source the change is about 400 lines added and 1,900 removed.

## How a sign-in works (Authorization Code with PKCE)

1. The app makes a random secret, the **code verifier**, and hashes it into the **code challenge**.
2. It opens Keycloak's login page in the system browser, sending only the challenge.
3. The user signs in on Keycloak's page. The app never sees the password.
4. Keycloak redirects back to `billbuddy://auth` with a one-time **code**.
5. The app swaps the code for tokens and sends the verifier. Keycloak hashes it and compares it with the challenge from step 2.
6. The app calls the API with the access token.

Why PKCE: a mobile app cannot keep a client secret, and another app could intercept the redirect and steal the code. Without the verifier the stolen code is useless.

## What the backend does with a token

1. Spring checks signature (using Keycloak's public keys), issuer, audience and expiry.
2. `KeycloakJwtAuthenticationConverter` reads the roles.
3. `UserProvisioningService` finds the BillBuddy user for the token's `sub`.
4. Controllers still receive the same numeric user id as before, so the business code did not change.

Details: [`apps/backend/docs/auth.md`](../apps/backend/docs/auth.md).

## Existing users

Their groups and expenses hang off the BillBuddy user row, which stays. Passwords are not copied across. The person registers once in Keycloak with the same email, verifies it, and the first request links the new account to the old row.

The link happens only for a **verified** email. Otherwise anyone could register your address and take over your data.

An upgraded database still holds the old password hashes and token tables. Nothing reads them, and a real migration would delete them once everyone has moved.

## Design decisions

- **RS256 rather than a shared secret.** Only Keycloak holds the private key; services get the public key and cannot create tokens.
- **Audience check.** A token Keycloak issued for another service is refused here.
- **Roles and membership together.** The `admin` role (RBAC) guards `/admin`. Access to a group depends on being its member (attribute based), so an admin who is not a member gets 403.
- **Logout.** It ends the Keycloak session and the refresh token. An access token already issued works until it expires, at most 15 minutes, because the API validates it without calling Keycloak. Token introspection would close that gap at the cost of a call per request.
- **Keycloak rather than an own authorization server or a hosted service.** Open source, runs beside the app, and gives OpenID Connect, lockout and an admin console without code. The cost is operating it.

## How it was tested

- 422 backend tests. The security tests run a real key server and sign real RS256 tokens, covering wrong issuer, wrong audience, expiry, a wrong key and unverified email.
- `scripts/auth_check.py` signs in against a running stack and checks PKCE, token misuse, roles, group membership, refresh rotation, and registration with email verification.
- An account and group created with the old backend are still there after switching to this one and registering the same email in Keycloak.
- By hand against a running stack: logout, password reset, email change and the lockout after wrong passwords.
- On the iOS simulator: password sign-in, sign-out and the registration page.
- The production-style Compose stack (Keycloak in production mode with Postgres, behind Nginx with TLS): the script passes; the admin console and `master` realm are not reachable from outside, while the console works through the loopback port; the login forms and SMS code endpoint are rate limited.
- Kubernetes on a local kind cluster: the script passes.

## What is not done

- It has not been deployed to AWS, and the Android app has never been run.
- One Keycloak replica. High availability needs its cache clustering set up and tested.
- Keycloak's production mail server needs credentials configured; development uses a mail catcher.
- The `exp://` redirect addresses are for development with Expo Go. Remove them for a real launch.
- Changing a realm file does not update a realm that already exists. Real changes would need a migration tool such as `keycloak-config-cli` or Terraform.
- There is no admin web page. The two `/admin` endpoints show the role check.
- The app has no link to Keycloak's account page, and after registering on a phone the user may need to tap **Log in** once more.
- Keycloak's pages use its default theme.
