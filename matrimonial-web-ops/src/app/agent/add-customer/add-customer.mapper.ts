import { RouOnboardingAnswer, RouOnboardingAnswers, rouToAmount } from 'rou-shared-lib';

import { AgentCustomerRequest, OfflinePaymentMode } from '../../shared/models/models';
import { environment } from '../../../environments/environment';
import { ADD_CUSTOMER_AMOUNT_KEYS, ADD_CUSTOMER_FIELD_KEYS, ADD_CUSTOMER_NON_PROFILE_KEYS } from './add-customer.constants';

function text(answer: RouOnboardingAnswer | undefined): string {
  return typeof answer === 'string' ? answer.trim() : '';
}

/**
 * The request body of `POST /agent/customers` from the form's answers: email and mobile (E.164 from the phone field)
 * on their own, the fee fields on their own (only when a fee applies and the agent ticked it), and every other answer
 * as `profile.<key>`. The form already drops empty answers, so optional fields left blank are simply absent.
 */
export function buildAgentCustomerRequest(answers: RouOnboardingAnswers, feeApplies: boolean, planId: string | null = null): AgentCustomerRequest {
  const profile: AgentCustomerRequest['profile'] = {};
  for (const [key, value] of Object.entries(answers)) {
    if (ADD_CUSTOMER_NON_PROFILE_KEYS.includes(key)) continue;
    if (ADD_CUSTOMER_AMOUNT_KEYS.includes(key)) {
      const amount = rouToAmount(value as number | string, environment.defaultCurrency);
      if (amount) profile[key] = amount;
      continue;
    }
    profile[key] = value;
  }
  const collected = feeApplies && answers[ADD_CUSTOMER_FIELD_KEYS.feeCollected] === true;
  const mode = text(answers[ADD_CUSTOMER_FIELD_KEYS.paymentMode]);
  const reference = text(answers[ADD_CUSTOMER_FIELD_KEYS.paymentReference]);
  return {
    email: text(answers[ADD_CUSTOMER_FIELD_KEYS.email]),
    mobile: text(answers[ADD_CUSTOMER_FIELD_KEYS.mobile]),
    profile,
    feeCollected: collected,
    paymentMode: collected && mode ? (mode as OfflinePaymentMode) : null,
    paymentReference: collected && reference ? reference : null,
    planId: collected && planId ? planId : null,
    consentCollected: collected && answers[ADD_CUSTOMER_FIELD_KEYS.consentCollected] === true,
  };
}

/** True when the fee was ticked as collected but no way of receiving it was chosen. */
export function isPaymentModeMissing(answers: RouOnboardingAnswers, feeApplies: boolean): boolean {
  return feeApplies && answers[ADD_CUSTOMER_FIELD_KEYS.feeCollected] === true && !text(answers[ADD_CUSTOMER_FIELD_KEYS.paymentMode]);
}

/** True when the deployment asks for the agent's consent and the fee was ticked as collected without it. */
export function isConsentMissing(answers: RouOnboardingAnswers, feeApplies: boolean, consentRequired: boolean): boolean {
  return consentRequired && feeApplies && answers[ADD_CUSTOMER_FIELD_KEYS.feeCollected] === true && answers[ADD_CUSTOMER_FIELD_KEYS.consentCollected] !== true;
}

/** True when the deployment needs a plan and the fee was ticked as collected without one. */
export function isPlanMissing(answers: RouOnboardingAnswers, feeApplies: boolean, planRequired: boolean, planId: string | null): boolean {
  return planRequired && feeApplies && answers[ADD_CUSTOMER_FIELD_KEYS.feeCollected] === true && !planId;
}
