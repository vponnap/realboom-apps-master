/**
 * How this portal is mounted. On its own (local development) it owns the whole origin: screens live at `/admin/...`
 * and `/agent/...` and it has its own login page. Inside Rider_Web (federation remote 'railcab-wallet') it is mounted
 * under a prefix, Rider_Web owns sign-in, and a user without wallet access is sent to Rider_Web's landing page
 * without ending their session (it is shared with every other Rider_Web screen).
 * Set once, by the remote entry, before any screen is created.
 */
const standalone = { base: '', loginPath: '/login', deniedPath: null as string | null };

/** Called by the remote entry: screens are mounted under `base` and `loginPath` / `deniedPath` belong to the host. */
export function enterHostMode(base: string, loginPath: string, deniedPath: string): void {
  standalone.base = base;
  standalone.loginPath = loginPath;
  standalone.deniedPath = deniedPath;
}

/** True when running inside Rider_Web. */
export function isHosted(): boolean {
  return standalone.deniedPath !== null;
}

/** An absolute in-app path of this portal, with the host prefix when mounted in Rider_Web (`/admin` -> `/wallet/admin`). */
export function walletPath(path: string): string {
  return `${standalone.base}${path}`;
}

/** The sign-in page: this portal's own, or Rider_Web's. */
export function loginPath(): string {
  return standalone.loginPath;
}

/** Where a signed-in user who may not use the portal is sent when hosted; null when standalone. */
export function deniedPath(): string | null {
  return standalone.deniedPath;
}
