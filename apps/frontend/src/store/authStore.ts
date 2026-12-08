import * as SecureStore from 'expo-secure-store';
import { create } from 'zustand';

import type { Tokens } from '../api/keycloak';
import { getProfile } from '../api/users';
import { setAccessToken, setOnSessionExpired, setOnTokensRefreshed, setRefreshToken } from '../api/tokenHolder';

const ACCESS_TOKEN_KEY = 'billbuddy.accessToken';
const REFRESH_TOKEN_KEY = 'billbuddy.refreshToken';
const USER_KEY = 'billbuddy.user';

export type AuthUser = {
  userId: number;
  email: string;
  fullName: string;
};

type AuthState = {
  user: AuthUser | null;
  accessToken: string | null;
  refreshToken: string | null;
  isHydrated: boolean;
  setSession: (tokens: Tokens) => Promise<void>;
  clearSession: () => Promise<void>;
  hydrate: () => Promise<void>;
};

export const useAuthStore = create<AuthState>((set) => ({
  user: null,
  accessToken: null,
  refreshToken: null,
  isHydrated: false,

  setSession: async ({ accessToken, refreshToken }) => {
    // Set the tokens first so the profile request below can go out authenticated.
    setAccessToken(accessToken);
    setRefreshToken(refreshToken);

    // Keycloak knows who signed in; the BillBuddy user id comes from the API, which creates
    // the account on first login.
    const profile = await getProfile();
    const user: AuthUser = { userId: profile.id, email: profile.email, fullName: profile.fullName };

    await Promise.all([
      SecureStore.setItemAsync(ACCESS_TOKEN_KEY, accessToken),
      SecureStore.setItemAsync(REFRESH_TOKEN_KEY, refreshToken),
      SecureStore.setItemAsync(USER_KEY, JSON.stringify(user)),
    ]);
    set({ user, accessToken, refreshToken });
  },

  clearSession: async () => {
    setAccessToken(null);
    setRefreshToken(null);
    await Promise.all([
      SecureStore.deleteItemAsync(ACCESS_TOKEN_KEY),
      SecureStore.deleteItemAsync(REFRESH_TOKEN_KEY),
      SecureStore.deleteItemAsync(USER_KEY),
    ]);
    set({ user: null, accessToken: null, refreshToken: null });
  },

  hydrate: async () => {
    const [accessToken, refreshToken, userJson] = await Promise.all([
      SecureStore.getItemAsync(ACCESS_TOKEN_KEY),
      SecureStore.getItemAsync(REFRESH_TOKEN_KEY),
      SecureStore.getItemAsync(USER_KEY),
    ]);
    setAccessToken(accessToken);
    setRefreshToken(refreshToken);
    const user = userJson ? (JSON.parse(userJson) as AuthUser) : null;
    set({
      user,
      accessToken,
      refreshToken,
      isHydrated: true,
    });
  },
}));

// Registered once at module load so api/client.ts's response interceptor
// can hand back a freshly-rotated token pair (or signal that the refresh
// token itself is dead) without importing this store directly -- see
// tokenHolder.ts for why that matters.
setOnTokensRefreshed(async (accessToken, refreshToken) => {
  await Promise.all([
    SecureStore.setItemAsync(ACCESS_TOKEN_KEY, accessToken),
    SecureStore.setItemAsync(REFRESH_TOKEN_KEY, refreshToken),
  ]);
  useAuthStore.setState({ accessToken, refreshToken });
});

setOnSessionExpired(() => {
  useAuthStore.getState().clearSession();
});
