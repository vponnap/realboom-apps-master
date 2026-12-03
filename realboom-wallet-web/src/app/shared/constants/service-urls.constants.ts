import { environment } from '../../../environments/environment';

/** Rider_WalletService through the gateway (`<host>/api/v1/wallet/...`; privileges WALLET_*). */
export const WALLET_URL = environment.walletApiUrl;
/** Admin / ops wallet endpoints (privileges WALLET_ADMIN_*). */
export const WALLET_ADMIN_URL = `${WALLET_URL}/admin`;
