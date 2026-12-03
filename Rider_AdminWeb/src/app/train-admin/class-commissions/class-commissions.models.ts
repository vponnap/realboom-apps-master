import { RouAmount } from 'rou-shared-lib';

/**
 * Wire shapes of /train/admin/class-commissions (property names are snake_case on the wire). A percentage commission carries
 * `commission_value` (the percentage, a plain number); a flat one carries `commission_amount` (`{ code, value }`). The other is null.
 */

export type CommissionType = 'flat' | 'percentage';

export interface ClassCommission {
  id: number;
  class_code: string;
  commission_type: CommissionType;
  /** The percentage (percentage commissions only). A legacy server also sent a flat amount here as a bare number. */
  commission_value: number | null;
  /** The amount (flat commissions only). */
  commission_amount?: RouAmount | null;
  description: string | null;
  updated_at: string | null;
}

export interface CreateClassCommission {
  class_code: string;
  commission_type: CommissionType;
  /** Percentage commissions only. */
  commission_value?: number;
  /** Flat commissions only. */
  commission_amount?: RouAmount;
  description?: string;
}

export type UpdateClassCommission = Partial<Omit<CreateClassCommission, 'class_code'>> & { reason?: string };

/** Raw value of the add/edit form: the percentage for a percentage commission, the amount for a flat one. */
export interface CommissionFormValue {
  class_code: string;
  commission_type: CommissionType;
  commission_value: number | null;
  commission_amount: RouAmount | null;
  description: string;
}
