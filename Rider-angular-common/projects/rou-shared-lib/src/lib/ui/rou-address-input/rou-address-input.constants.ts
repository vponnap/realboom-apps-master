import { RouAddress } from './rou-address.model';

/** Indian 6-digit pincode (no leading zero). */
export const ROU_INDIAN_PINCODE_PATTERN = /^[1-9][0-9]{5}$/;

export const ROU_ADDRESS_DEFAULT_COUNTRY = 'India';

export function rouEmptyAddress(): RouAddress {
  return { lines: '', city: '', state: '', country: ROU_ADDRESS_DEFAULT_COUNTRY, pincode: '', landmark: '' };
}
