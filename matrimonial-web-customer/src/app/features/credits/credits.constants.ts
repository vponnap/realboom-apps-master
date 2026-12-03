export const CREDITS_SCREEN_KEY = 'credits.wallet';

/** Entries per page of the history. */
export const CREDITS_PAGE_SIZE = 20;

/** Rider_WalletService paths below `environment.walletApiUrl`. */
export const WALLET_PATHS = {
  me: '/me',
  transactions: '/me/transactions',
} as const;

/** Translation key of a journal type; an unknown type shows its code. */
export function journalTypeKey(type: string): string {
  return `customerApp.credits.types.${type}`;
}
