// OAuth 2.0 Authorization Code flow with PKCE against Keycloak. The password is typed into
// Keycloak's page in the system browser, so this app never sees it. A mobile app cannot keep a
// client secret, which is why PKCE proves that whoever redeems the code also started the login.
import * as AuthSession from 'expo-auth-session';
import * as WebBrowser from 'expo-web-browser';

import { ENV } from '../config/env';

WebBrowser.maybeCompleteAuthSession();

const PROTOCOL = `${ENV.KEYCLOAK_ISSUER}/protocol/openid-connect`;

const discovery: AuthSession.DiscoveryDocument = {
  authorizationEndpoint: `${PROTOCOL}/auth`,
  tokenEndpoint: `${PROTOCOL}/token`,
  endSessionEndpoint: `${PROTOCOL}/logout`,
};

export type Tokens = {
  accessToken: string;
  refreshToken: string;
};

function toTokens(response: AuthSession.TokenResponse): Tokens {
  if (!response.refreshToken) {
    throw new Error('Keycloak did not return a refresh token');
  }
  return { accessToken: response.accessToken, refreshToken: response.refreshToken };
}

// billbuddy://auth in a real build, exp://<host>/--/auth inside Expo Go. Both must be listed as
// redirect URIs of the client in infra/keycloak/realms/billbuddy-realm.json.
const redirectUri = () => AuthSession.makeRedirectUri({ scheme: 'billbuddy', path: 'auth' });

/** Returns null if the user closed the browser without signing in. */
export async function signIn(mode: 'login' | 'register'): Promise<Tokens | null> {
  const request = new AuthSession.AuthRequest({
    clientId: ENV.KEYCLOAK_CLIENT_ID,
    redirectUri: redirectUri(),
    scopes: ['openid', 'profile', 'email'],
    usePKCE: true,
    extraParams: mode === 'register' ? { prompt: 'create' } : {},
  });

  const result = await request.promptAsync(discovery);
  if (result.type === 'cancel' || result.type === 'dismiss') {
    return null;
  }
  if (result.type !== 'success') {
    throw new Error('Sign in failed. Please try again.');
  }

  const response = await AuthSession.exchangeCodeAsync(
    {
      clientId: ENV.KEYCLOAK_CLIENT_ID,
      code: result.params.code,
      redirectUri: redirectUri(),
      extraParams: { code_verifier: request.codeVerifier! },
    },
    discovery
  );
  return toTokens(response);
}

// Keycloak rotates refresh tokens: each one works once, and the response carries the next.
export async function refreshTokens(refreshToken: string): Promise<Tokens> {
  const response = await AuthSession.refreshAsync(
    { clientId: ENV.KEYCLOAK_CLIENT_ID, refreshToken },
    discovery
  );
  return toTokens(response);
}

/** Ends the Keycloak session, which also makes the browser's single sign-on cookie useless. */
export async function endSession(refreshToken: string): Promise<void> {
  await fetch(discovery.endSessionEndpoint!, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({
      client_id: ENV.KEYCLOAK_CLIENT_ID,
      refresh_token: refreshToken,
    }).toString(),
  });
}
