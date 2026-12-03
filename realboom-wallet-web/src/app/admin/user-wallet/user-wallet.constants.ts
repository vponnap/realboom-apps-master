import { AccountType } from '../shared/wallet.models';

/** Route parameter holding the user id. */
export const USER_ID_PARAM = 'userId';

/** Account types a manual adjustment may target (system accounts are only moved by posting rules). */
export const ADJUSTABLE_ACCOUNT_TYPES: readonly AccountType[] = ['CUSTOMER_WALLET', 'AGENT_FLOAT', 'AGENT_EARNINGS'];
