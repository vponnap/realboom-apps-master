/** How a dispute can be resolved (codes from the service; labels come from translation keys). */
export const DISPUTE_OUTCOMES = ['REJECTED', 'REVERSED', 'WRITTEN_OFF'] as const;

/** Status filter choices; an empty value means all. */
export const DISPUTE_STATUS_FILTERS = ['OPEN', ''] as const;

/** Longest reason or note the service accepts. */
export const DISPUTE_TEXT_MAX = 500;

/** Pattern of a money amount with at most two decimals. */
export const DISPUTE_AMOUNT_PATTERN = /^\d{1,16}(\.\d{1,2})?$/;
