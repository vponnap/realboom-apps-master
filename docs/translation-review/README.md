# Translation review pack

`*-new-strings.csv` lists every string added since 2026-10-08 (idle timeout, privilege/customer/fleet/report-job screens, sidebar badge and others) in all 7 languages. The six non-English columns are AI-written; `en` is the source.

For each language the reviewer checks meaning in context (key names show the screen), tone, and that `{{placeholders}}` are kept as-is. Write corrections in the language column and a note in `reviewer_notes`. Do not translate API codes, currency codes or brand names.

To apply corrections: edit the value in `src/assets/i18n/<lang>.json` of the same app (key = dotted path). Run `node scripts/merge-i18n-fragments.mjs --check` in Rider_AdminWeb afterwards; it verifies all 7 files still have the same keys and placeholders.
