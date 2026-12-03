/**
 * Patterns that bypass the user timezone when they display a date. Use `| rouDate` in templates and
 * RouTimezoneService (formatDateTime / formatLocale) in code instead; see docs/TIMEZONE_CONTRACT.md.
 */
export const DATE_DISPLAY_FORBIDDEN: ReadonlyArray<{ name: string; pattern: RegExp }> = [
  { name: "the Angular 'date' pipe (use | rouDate)", pattern: /(?<!\|)\|\s*date\b/ },
  { name: 'DatePipe (use RouDatePipe or RouTimezoneService)', pattern: /\bDatePipe\b/ },
  { name: "formatDate from '@angular/common' (use RouTimezoneService.formatDateTime)", pattern: /import\s*\{[^}]*\bformatDate\b[^}]*\}\s*from\s*'@angular\/common'/ },
  { name: 'toLocaleDateString / toLocaleTimeString (use RouTimezoneService.formatLocale)', pattern: /\.toLocale(?:Date|Time)String\(/ },
  { name: 'toLocaleString with date options (use RouTimezoneService.formatLocale)', pattern: /\.toLocaleString\(\s*[^,)]+,\s*\{\s*(?:day|month|year|hour|dateStyle|timeStyle)/ },
  { name: 'new Date(...).toLocaleString (use RouTimezoneService.formatLocale)', pattern: /new Date\([^)]*\)\.toLocaleString\(/ },
];

/** Justified exceptions: file path (relative to the app root, forward slashes) mapped to the reason it is allowed. */
export const DATE_DISPLAY_ALLOWLIST: Readonly<Record<string, string>> = {
  'src/app/payments/payment-invoice/payment-invoice.ts':
    "Prints the sale time with a fixed ' IST' suffix; the zone is part of the invoice text, so it must stay in IST. Needs a product decision.",
};
