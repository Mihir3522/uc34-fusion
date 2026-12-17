declare global {
  interface Window {
    __UC34__?: { oidcAuthority: string; oidcClientId: string; mock?: boolean };
  }
}

export const config = {
  oidcAuthority: window.__UC34__?.oidcAuthority ?? '/auth/realms/uc34',
  oidcClientId: window.__UC34__?.oidcClientId ?? 'uc34-web',
  mock: Boolean(window.__UC34__?.mock),
};
