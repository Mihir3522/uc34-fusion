import { UserManager, WebStorageStateStore, type User } from 'oidc-client-ts';
import { config } from './config';

/** Keycloak sign-in (Authorization Code + PKCE). Tokens are kept in sessionStorage only. */
export const userManager = new UserManager({
  authority: config.oidcAuthority,
  client_id: config.oidcClientId,
  redirect_uri: `${window.location.origin}/`,
  post_logout_redirect_uri: `${window.location.origin}/`,
  response_type: 'code',
  scope: 'openid profile',
  automaticSilentRenew: true,
  userStore: new WebStorageStateStore({ store: window.sessionStorage }),
});

let current: User | null = null;

export async function ensureSignedIn(): Promise<User | null> {
  if (config.mock) return null;
  const url = new URL(window.location.href);
  if (url.searchParams.has('code') && url.searchParams.has('state')) {
    current = await userManager.signinRedirectCallback();
    window.history.replaceState({}, document.title, '/');
    return current;
  }
  current = await userManager.getUser();
  if (!current || current.expired) {
    await userManager.signinRedirect();
    return null;
  }
  return current;
}

userManager.events.addUserLoaded((u) => {
  current = u;
});

export function accessToken(): string | undefined {
  return current?.access_token;
}

export function signOut(): Promise<void> {
  return userManager.signoutRedirect();
}
