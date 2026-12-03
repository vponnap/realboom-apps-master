/** A calendar date as a native `<input type="date">` gives it: yyyy-MM-dd. */
export const ISO_DATE_ONLY_PATTERN = /^\d{4}-\d{2}-\d{2}$/;

/** The local calendar date of `date` as yyyy-MM-dd (the value and `max` format of a native date input). */
export function toIsoDate(date: Date): string {
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}
