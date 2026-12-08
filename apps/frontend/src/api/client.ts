import axios from 'axios';

import { ENV } from '../config/env';
import { refreshTokens } from './keycloak';
import { getAccessToken, getRefreshToken, notifySessionExpired, notifyTokensRefreshed } from './tokenHolder';

export const apiClient = axios.create({
  baseURL: ENV.API_BASE_URL,
  headers: {
    'Content-Type': 'application/json',
  },
});

apiClient.interceptors.request.use((config) => {
  const accessToken = getAccessToken();
  if (accessToken) {
    config.headers.Authorization = `Bearer ${accessToken}`;
  }
  return config;
});

// Access tokens are short-lived (15 minutes) by design; Keycloak also issues a refresh token so
// the user is not sent back to the login page that often. Concurrent requests that all get a 401
// around the same moment must share one refresh attempt -- Keycloak rotates the refresh token, so
// a second call using the same, now stale, token would fail and end the session.
let refreshInFlight: Promise<string | null> | null = null;

async function refreshAccessToken(): Promise<string | null> {
  const refreshToken = getRefreshToken();
  if (!refreshToken) return null;
  const tokens = await refreshTokens(refreshToken);
  notifyTokensRefreshed(tokens.accessToken, tokens.refreshToken);
  return tokens.accessToken;
}

apiClient.interceptors.response.use(
  (response) => response,
  async (error) => {
    const original = error.config;
    const status = error.response?.status;
    // 401 means the access token is missing or expired, so refresh and retry once.
    // 403 is a real permission error and is passed straight to the caller.
    if (status === 401 && original && !original._retriedAfterRefresh) {
      original._retriedAfterRefresh = true;
      try {
        refreshInFlight = refreshInFlight ?? refreshAccessToken();
        const newAccessToken = await refreshInFlight;
        refreshInFlight = null;
        if (newAccessToken) {
          original.headers = original.headers ?? {};
          original.headers.Authorization = `Bearer ${newAccessToken}`;
          return apiClient(original);
        }
      } catch {
        refreshInFlight = null;
      }
      // Refresh itself failed (refresh token expired/revoked too) -- there's
      // no recovering this session short of a fresh login.
      notifySessionExpired();
    }
    return Promise.reject(error);
  }
);
