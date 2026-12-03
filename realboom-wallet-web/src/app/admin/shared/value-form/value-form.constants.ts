import { WALLET_PRIVILEGES } from '../wallet.constants';

/** Money actions an admin can run on one user's wallet. */
export type WalletValueAction = 'grant' | 'adjust' | 'topup' | 'creditLimit';

export interface ValueActionTexts {
  titleKey: string;
  confirmKey: string;
  submitKey: string;
  successKey: string;
  errorKey: string;
  icon: string;
  /** Privilege of the endpoint the action calls. */
  privilege: string;
}

export const VALUE_ACTION_TEXTS: Readonly<Record<WalletValueAction, ValueActionTexts>> = {
  grant: {
    titleKey: 'adminWallet.actions.grant.title',
    confirmKey: 'adminWallet.actions.grant.confirm',
    submitKey: 'adminWallet.actions.grant.submit',
    successKey: 'adminWallet.actions.grant.success',
    errorKey: 'adminWallet.actions.grant.error',
    icon: 'bi-gift',
    privilege: WALLET_PRIVILEGES.grantCreate,
  },
  adjust: {
    titleKey: 'adminWallet.actions.adjust.title',
    confirmKey: 'adminWallet.actions.adjust.confirm',
    submitKey: 'adminWallet.actions.adjust.submit',
    successKey: 'adminWallet.actions.adjust.success',
    errorKey: 'adminWallet.actions.adjust.error',
    icon: 'bi-sliders',
    privilege: WALLET_PRIVILEGES.adjustmentCreate,
  },
  topup: {
    titleKey: 'adminWallet.actions.topup.title',
    confirmKey: 'adminWallet.actions.topup.confirm',
    submitKey: 'adminWallet.actions.topup.submit',
    successKey: 'adminWallet.actions.topup.success',
    errorKey: 'adminWallet.actions.topup.error',
    icon: 'bi-plus-circle',
    privilege: WALLET_PRIVILEGES.agentFloatTopup,
  },
  creditLimit: {
    titleKey: 'adminWallet.actions.creditLimit.title',
    confirmKey: 'adminWallet.actions.creditLimit.confirm',
    submitKey: 'adminWallet.actions.creditLimit.submit',
    successKey: 'adminWallet.actions.creditLimit.success',
    errorKey: 'adminWallet.actions.creditLimit.error',
    icon: 'bi-speedometer2',
    privilege: WALLET_PRIVILEGES.agentCreditLimitUpdate,
  },
};
