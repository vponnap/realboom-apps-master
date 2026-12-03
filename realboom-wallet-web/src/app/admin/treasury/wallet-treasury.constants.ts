/** Directions of a budget change (codes sent to the service; labels come from translation keys). */
export const TREASURY_DIRECTIONS = ['ADD', 'REMOVE'] as const;

/** Longest note the service accepts. */
export const TREASURY_NOTE_MAX = 500;

/** Pattern of a money amount with at most two decimals. */
export const TREASURY_AMOUNT_PATTERN = /^\d{1,16}(\.\d{1,2})?$/;
