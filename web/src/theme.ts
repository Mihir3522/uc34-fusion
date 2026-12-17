/** Light / dark theme. Follows the device setting until the user chooses; the choice is kept per browser. */
export type Theme = 'light' | 'dark';

function stored(): Theme | null {
  try {
    const v = window.localStorage.getItem('uc34.theme');
    return v === 'light' || v === 'dark' ? v : null;
  } catch {
    return null;
  }
}

function system(): Theme {
  return window.matchMedia?.('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
}

export function currentTheme(): Theme {
  return document.documentElement.dataset.theme === 'dark' ? 'dark' : 'light';
}

export function applyTheme(theme: Theme, remember: boolean): void {
  document.documentElement.dataset.theme = theme;
  if (remember) {
    try {
      window.localStorage.setItem('uc34.theme', theme);
    } catch {
      /* storage unavailable: the choice lasts for this page only */
    }
  }
}

applyTheme(stored() ?? system(), false);
