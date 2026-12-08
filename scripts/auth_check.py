#!/usr/bin/env python3
"""End-to-end check of authentication and authorization against a running local stack.

    scripts/start-dev.sh
    python3 scripts/auth_check.py

Creates a few demo users (development only), then signs in the same way the apps do
(Authorization Code + PKCE, and SAML through the partner identity provider) and checks
what each caller may and may not do. It also registers a throwaway account and reads the
verification email from Mailpit. Standard library only.
"""
import base64
import hashlib
import html.parser
import json
import os
import re
import secrets
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

KEYCLOAK = os.environ.get("KEYCLOAK_URL", "http://localhost:8180")
# Only differs behind a reverse proxy that keeps /admin private.
KEYCLOAK_ADMIN = os.environ.get("KEYCLOAK_ADMIN_URL", KEYCLOAK)
API = os.environ.get("API_URL", "http://localhost:8080/api/v1")
MAILPIT = os.environ.get("MAILPIT_URL", "http://localhost:8025")
ADMIN_USER = os.environ.get("KC_BOOTSTRAP_ADMIN_USERNAME", "admin")
ADMIN_PASSWORD = os.environ.get("KC_BOOTSTRAP_ADMIN_PASSWORD", "admin-dev-only")
DEMO_PASSWORD = os.environ.get("DEMO_PASSWORD", "Demo-pass-123")  # local demo accounts only

REALM = f"{KEYCLOAK}/realms/billbuddy"
CLIENT = "billbuddy-mobile"
REDIRECT = "billbuddy://auth"

ALICE = ("alice@example.com", "Alice", "Demo", "billbuddy", False)
ADMIN = ("admin@billbuddy.local", "Ada", "Admin", "billbuddy", True)
PARTNER = ("sam@partner.test", "Sam", "Partner", "partner-idp", False)

failures = []


def check(description, condition, detail=""):
    print(f"  {'PASS' if condition else 'FAIL'}  {description}" + (f"  [{detail}]" if detail else ""))
    if not condition:
        failures.append(description)


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


OPENER = urllib.request.build_opener(NoRedirect)


def http(url, data=None, headers=None, method=None):
    """Returns (status, headers, body text) without following redirects or raising on errors."""
    request = urllib.request.Request(url, data=data, headers=headers or {}, method=method)
    try:
        with OPENER.open(request, timeout=30) as response:
            return response.status, response.headers, response.read().decode()
    except urllib.error.HTTPError as error:
        return error.code, error.headers, error.read().decode()


def post_form(url, fields, headers=None):
    return http(url, urllib.parse.urlencode(fields).encode(),
                {"Content-Type": "application/x-www-form-urlencoded", **(headers or {})})


def api(path, token=None, body=None, method=None):
    headers = {"Authorization": f"Bearer {token}"} if token else {}
    data = None
    if body is not None:
        headers["Content-Type"] = "application/json"
        data = json.dumps(body).encode()
    return http(API + path, data, headers, method)


# ---------------------------------------------------------------- demo users (Keycloak admin API)

def setup_demo_users():
    status, _, body = post_form(f"{KEYCLOAK_ADMIN}/realms/master/protocol/openid-connect/token", {
        "grant_type": "password", "client_id": "admin-cli",
        "username": ADMIN_USER, "password": ADMIN_PASSWORD})
    if status != 200:
        sys.exit(f"Cannot sign in to the Keycloak admin API ({status}). Is the dev stack running?")
    auth = {"Authorization": "Bearer " + json.loads(body)["access_token"], "Content-Type": "application/json"}

    for email, first, last, realm, is_admin in (ALICE, ADMIN, PARTNER):
        base = f"{KEYCLOAK_ADMIN}/admin/realms/{realm}"
        username = email  # both realms use the email to log in
        http(f"{base}/users", json.dumps({
            "username": username, "email": email, "firstName": first, "lastName": last,
            "enabled": True, "emailVerified": True,
            "credentials": [{"type": "password", "value": DEMO_PASSWORD, "temporary": False}],
        }).encode(), auth)
        _, _, found = http(f"{base}/users?exact=true&email={urllib.parse.quote(email)}", headers=auth)
        user_id = json.loads(found)[0]["id"]
        if is_admin:
            _, _, role = http(f"{base}/roles/admin", headers=auth)
            http(f"{base}/users/{user_id}/role-mappings/realm", f"[{role}]".encode(), auth)


# ---------------------------------------------------------------- a minimal "browser" for logins

class Forms(html.parser.HTMLParser):
    def __init__(self):
        super().__init__()
        self.forms = []

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if tag == "form":
            self.forms.append({"action": attrs.get("action", ""), "inputs": {}})
        elif tag == "input" and self.forms and attrs.get("name"):
            self.forms[-1]["inputs"][attrs["name"]] = attrs.get("value", "")


class Browser:
    """Keeps cookies and follows redirects until there is a page to read or the app is reached."""

    def __init__(self):
        self.cookies = {}  # (name, path) -> value: each realm has same-named cookies on its own path

    def open(self, url, data=None):
        """Returns (url, status, body). A url starting with REDIRECT means we are back in the app."""
        for _ in range(25):
            path = urllib.parse.urlsplit(url).path
            jar = "; ".join(f"{name}={value}" for (name, scope), value in self.cookies.items()
                            if path.startswith(scope))
            headers = {"Cookie": jar} if jar else {}
            if data is None:
                status, response, body = http(url, headers=headers)
            else:
                status, response, body = post_form(url, data, headers)
            for header in response.get_all("Set-Cookie") or []:
                parts = [part.strip() for part in header.split(";")]
                name, _, value = parts[0].partition("=")
                scope = next((p[5:] for p in parts[1:] if p.lower().startswith("path=")), "/")
                self.cookies[(name, scope)] = value

            location = response.get("Location")
            if status not in (302, 303) or not location:
                return url, status, body
            if location.startswith(REDIRECT):
                return location, status, body
            url, data = urllib.parse.urljoin(url, location), None
        raise RuntimeError("too many redirects")


def first_form(body):
    parser = Forms()
    parser.feed(body)
    return next((form for form in parser.forms if form["action"]), None)


def callback_params(url):
    return dict(urllib.parse.parse_qsl(urllib.parse.urlsplit(url).query))


def browse(url, username, password):
    """Submits login and SAML forms until Keycloak redirects back to the app."""
    browser = Browser()
    url, status, body = browser.open(url)
    for _ in range(10):
        if url.startswith(REDIRECT):
            return callback_params(url)
        form = first_form(body)
        if status != 200 or not form:
            raise RuntimeError(f"login stopped with HTTP {status} at {url}")
        fields = dict(form["inputs"])
        if "password" in fields:
            fields.update(username=username, password=password)
        elif not {"SAMLRequest", "SAMLResponse"} & fields.keys():
            raise RuntimeError(f"unexpected page during login: {url}")
        url, status, body = browser.open(urllib.parse.urljoin(url, form["action"]), fields)
    raise RuntimeError("too many login pages")


def verification_link(email):
    for _ in range(20):
        _, _, found = http(f"{MAILPIT}/api/v1/search?query={urllib.parse.quote('to:' + email)}")
        messages = json.loads(found)["messages"]
        if messages:
            _, _, message = http(f"{MAILPIT}/api/v1/message/{messages[0]['ID']}")
            return re.search(r"https?://\S*action-token\S*", json.loads(message)["Text"]).group(0)
        time.sleep(0.5)
    raise RuntimeError(f"no verification email arrived for {email}")


def register(email):
    """Signs up like a new user: details, emailed link, then password. Returns (waited, tokens)."""
    browser = Browser()
    verifier, challenge = pkce_pair()
    url, _, body = browser.open(authorize_url(challenge, prompt="create"))
    form = first_form(body)
    url, _, body = browser.open(urllib.parse.urljoin(url, form["action"]),
                                {**form["inputs"], "email": email, "firstName": "New", "lastName": "User"})
    waited = not url.startswith(REDIRECT) and "verify your email" in body

    url, _, body = browser.open(verification_link(email))
    form = first_form(body)
    url, _, _ = browser.open(urllib.parse.urljoin(url, form["action"]),
                             {**form["inputs"], "password-new": DEMO_PASSWORD, "password-confirm": DEMO_PASSWORD})
    status, tokens = token_request(grant_type="authorization_code", code=callback_params(url)["code"],
                                   redirect_uri=REDIRECT, code_verifier=verifier)
    if status != 200:
        raise RuntimeError(f"code exchange failed: {tokens}")
    return waited, tokens


def pkce_pair():
    verifier = secrets.token_urlsafe(48)
    challenge = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode()).digest()).rstrip(b"=").decode()
    return verifier, challenge


def authorize_url(challenge, **extra):
    query = {"client_id": CLIENT, "redirect_uri": REDIRECT, "response_type": "code",
             "scope": "openid", "state": secrets.token_urlsafe(8), **extra}
    if challenge:
        query.update(code_challenge=challenge, code_challenge_method="S256")
    return f"{REALM}/protocol/openid-connect/auth?" + urllib.parse.urlencode(query)


def token_request(**fields):
    status, _, body = post_form(f"{REALM}/protocol/openid-connect/token", {"client_id": CLIENT, **fields})
    return status, json.loads(body)


def sign_in(email, **extra):
    verifier, challenge = pkce_pair()
    code = browse(authorize_url(challenge, **extra), email, DEMO_PASSWORD)["code"]
    status, tokens = token_request(grant_type="authorization_code", code=code,
                                   redirect_uri=REDIRECT, code_verifier=verifier)
    if status != 200:
        raise RuntimeError(f"code exchange failed: {tokens}")
    return tokens


def decode(token, part):
    segment = token.split(".")[part]
    return json.loads(base64.urlsafe_b64decode(segment + "=" * (-len(segment) % 4)))


# ---------------------------------------------------------------- the checks

def main():
    setup_demo_users()

    print("\nAuthorization Code + PKCE")
    alice = sign_in(ALICE[0])
    access = alice["access_token"]
    claims = decode(access, 1)
    check("sign-in returns tokens", bool(access and alice.get("refresh_token")))
    check("access token is signed with RS256", decode(access, 0)["alg"] == "RS256", decode(access, 0)["alg"])
    check("issuer is the billbuddy realm", claims["iss"] == REALM)
    check("audience includes billbuddy-api", "billbuddy-api" in claims["aud"], str(claims["aud"]))

    refused = browse_error(authorize_url(None))
    check("a login without PKCE is refused", refused == "invalid_request", refused)

    _, challenge = pkce_pair()
    code = browse(authorize_url(challenge), ALICE[0], DEMO_PASSWORD)["code"]
    status, _ = token_request(grant_type="authorization_code", code=code, redirect_uri=REDIRECT,
                              code_verifier=secrets.token_urlsafe(48))
    check("a stolen code is useless without the verifier", status == 400, str(status))

    status, _ = token_request(grant_type="password", username=ALICE[0], password=DEMO_PASSWORD)
    check("the app cannot send passwords itself (password grant off)", status in (400, 401), str(status))

    print("\nResource server")
    status, _, body = api("/users/me", access)
    check("the API accepts the access token", status == 200 and json.loads(body)["email"] == ALICE[0], str(status))
    status, headers, _ = api("/users/me")
    check("no token gives 401 with a Bearer challenge",
          status == 401 and headers.get("WWW-Authenticate", "").startswith("Bearer"), str(status))
    check("a refresh token is refused as an access token", api("/users/me", alice["refresh_token"])[0] == 401)
    check("an ID token is refused as an access token", api("/users/me", alice["id_token"])[0] == 401)
    header, payload, signature = access.split(".")
    forged = base64.urlsafe_b64encode(json.dumps(
        {**claims, "realm_access": {"roles": ["admin"]}}).encode()).rstrip(b"=").decode()
    check("a token edited to add the admin role is refused",
          api("/admin/users", f"{header}.{forged}.{signature}")[0] == 401)

    print("\nRole based access (RBAC)")
    admin = sign_in(ADMIN[0])["access_token"]
    check("a normal user gets 403 on /admin/users", api("/admin/users", access)[0] == 403)
    check("an admin gets 200 on /admin/users", api("/admin/users", admin)[0] == 200)

    print("\nOwnership and membership (attribute based)")
    status, _, body = api("/groups", access, {"name": "Auth check", "defaultCurrency": "EUR"})
    check("alice creates a group", status == 201, str(status))
    if status == 201:
        group = json.loads(body)["id"]
        check("alice, a member, can open it", api(f"/groups/{group}", access)[0] == 200)
        check("a platform admin who is not a member cannot", api(f"/groups/{group}", admin)[0] == 403)
        api(f"/groups/{group}", access, method="DELETE")

    print("\nRefresh token rotation")
    status, rotated = token_request(grant_type="refresh_token", refresh_token=alice["refresh_token"])
    check("refresh returns a new refresh token",
          status == 200 and rotated["refresh_token"] != alice["refresh_token"], str(status))
    status, _ = token_request(grant_type="refresh_token", refresh_token=alice["refresh_token"])
    check("replaying the old refresh token is refused", status == 400, str(status))
    if "refresh_token" in rotated:
        status, _ = token_request(grant_type="refresh_token", refresh_token=rotated["refresh_token"])
        check("the replay also ends the session", status == 400, str(status))

    print("\nSelf registration")
    email = f"new-{secrets.token_hex(4)}@example.com"
    waited, new_user = register(email)
    check("no access until the email address is verified", waited)
    status, _, body = api("/users/me", new_user["access_token"])
    check("a verified new account gets a BillBuddy profile on first request",
          status == 200 and json.loads(body)["email"] == email, str(status))

    print("\nSAML sign-in through the partner identity provider")
    partner = sign_in(PARTNER[0], kc_idp_hint="partner-sso")["access_token"]
    status, _, body = api("/users/me", partner)
    check("a partner employee signs in with SAML and reaches the API",
          status == 200 and json.loads(body)["email"] == PARTNER[0], str(status))

    print(f"\n{'All checks passed.' if not failures else f'{len(failures)} check(s) failed.'}")
    sys.exit(1 if failures else 0)


def browse_error(url):
    """The error Keycloak sends back to the app for a bad authorization request."""
    try:
        return browse(url, "", "").get("error", "no error")
    except RuntimeError as failure:
        return str(failure)


if __name__ == "__main__":
    main()
