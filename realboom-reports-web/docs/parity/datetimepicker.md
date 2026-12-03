# Date/time picker drop-in (parity)

The source app used `@mat-datetimepicker/core` ^17, which has no Angular 21 release. `src/app/shared/datetimepicker/`
replaces it with the same selectors, inputs, outputs and methods, built only from Angular 21, Material 21 and CDK
(`MatCalendar`, CDK overlay, `MatFormField`). `DatetimepickerModule` is imported and exported by `shared/material.module.ts`.

## Files

| File | Role |
|---|---|
| `datetimepicker.module.ts` | `DatetimepickerModule` (replaces `MatDatetimepickerModule` and `MatNativeDatetimeModule`) |
| `datetimepicker-input.directive.ts` | `input[matDatetimepicker]`: ControlValueAccessor + Validator, typed-text parsing |
| `datetimepicker.component.ts` | `<mat-datetimepicker>`: state, `open()`/`close()`, overlay |
| `datetimepicker-content.component.*` | the popup: `MatCalendar`, hour grid, minute grid, header |
| `datetimepicker-toggle.component.*` | `<mat-datetimepicker-toggle [for]>` and `[matDatetimepickerToggleIcon]` |
| `datetimepicker.helpers.ts` | pure parsing, formatting, interval and compare functions |
| `datetimepicker.constants.ts` | types, defaults, translation keys, error names |
| `datetimepicker.scss`, `datetimepicker-toggle.scss` | host theme variables, dark mode, RTL |
| `i18n-fragments/datetimepicker.<lang>.json` | `reports.common.datetimepicker.*` in en hi ta te kn ml ar |

All components and the directive are `standalone: false`.

## API mapping

| Original | Drop-in |
|---|---|
| `[matDatetimepicker]="p"` on `<input matInput>`, ngModel / formControl with JS `Date` | same selector and input; `writeValue` takes a Date (ISO string / epoch also accepted), `onChange` emits a Date or `null` |
| directive `[min]`, `[max]`, `[matDatetimepickerFilter]`, `[value]`, `[disabled]` | same |
| directive outputs `(dateChange)`, `(dateInput)` (event with `value`, `target`, `targetElement`) | same (`DatetimepickerInputEvent`) |
| validation errors `matDatetimepickerParse`, `...Min`, `...Max`, `...Filter` | same names and payloads |
| `<mat-datetimepicker #p type="time\|datetime\|date\|month">` | same; `type` default `date` |
| inputs `mode`, `startView` (`month year multi-year clock`), `startAt`, `openOnFocus`, `timeInterval`, `twelvehour`, `touchUi`, `multiYearSelector`, `disabled`, `panelClass` | same names. `mode`: portrait/landscape/auto controls the header layout. `multiYearSelector` starts the calendar on the multi-year grid. `touchUi` opens a centred modal |
| outputs `(opened)`, `(closed)`, `(selectedChanged)`, `(monthSelected)`, `(yearSelected)` | same |
| methods / properties `open()`, `close()`, `select()`, `registerInput()`, `selected`, `id`, `disabled` | same (`isOpen` added for the opened state) |
| `<mat-datetimepicker-toggle [for]="p" matSuffix\|matIconSuffix>`, `[tabIndex]`, `[disabled]`, `aria-label`, custom icon `[matDatetimepickerToggleIcon]` | same |
| `MatNativeDatetimeModule` (native Date adapter) | not needed: the popup provides `provideNativeDateAdapter()` itself |
| `(mousedown)="p.open(); $event.preventDefault()"` on the input (used by the source) | works unchanged (`open()` is idempotent) |

## Behaviour of the source templates

* `type="time"`, `[timeInterval]="5"`, `[openOnFocus]="true"`, `mode="portrait"`, `placeholder="e.g., 10:30"`: input shows `HH:mm` (24 hour). Popup opens on focus or via the toggle, shows the hours 00-23, then the minutes 00, 05 ... 55; picking the minute commits a Date (today, or the day of the current value) and closes. Typing `10:30`, `7:05`, `10:30:15`, `1:30 PM` is parsed.
* `type="datetime"`: calendar, then hours, then minutes, then commit. Input shows `dd/MM/yyyy HH:mm`; typing that, or `yyyy-MM-ddTHH:mm`, is parsed.
* `type="time"` with a model already holding a Date (the source converts "HH:mm" strings to Dates before binding): the current hour is selected, minutes start at the value snapped down to the interval.
* Required validation (`required`, `mat-error`) works through the normal Angular validators; `null` is written for empty or unreadable text.

## Differences

None that the source templates can observe. The following differ from the original library in ways the source does not use:

1. Hour/minute selection is a button grid instead of the round analog clock face (the task allowed "clock or hour/minute selection"). Arrow keys move between cells.
2. Input text format is fixed (`dd/MM/yyyy`, `HH:mm`, `MM/yyyy`; `h:mm AM/PM` with `twelvehour`) instead of coming from `MAT_DATETIME_FORMATS`/locale; parsing accepts more shapes than it prints.
3. `[min]`/`[max]` are compared at the precision of the type (day, month, minute of the day for time, minute for datetime). For `type="time"` the day is ignored.
4. A time picker also accepts a plain `"HH:mm"` string from the model (the original returned null).
5. `MAT_DATETIME_FORMATS`, `DatetimeAdapter`, `calendarHeaderComponent` and the `MatDatetimepickerFilterType` are not provided (not used by the source).
6. Look: the popup follows the Rider_Web theme (`--field-*`, `--edu-*`, `--brand-chip`, `--theme-soft-*`), dark mode through those variables, RTL through logical properties; calendar month/day labels still come from Material's own English `MatDatepickerIntl` and the native Intl, so they are not translated by this module.

## Translation keys

`reports.common.datetimepicker.*`: `dialog toggleDate toggleTime toggleDateTime toggleMonth selectDate selectHour selectMinute hours minutes hourOption minuteOption am pm period`. Fragments are in `i18n-fragments/datetimepicker.<lang>.json` (7 languages) and still need `node scripts/merge-i18n-fragments.mjs` (left to the coordinator because other areas' fragments are in the folder). Non-English text is AI-written and needs a native-speaker review.

## Verification

* `datetimepicker.helpers.spec.ts` (10 tests) and `datetimepicker.spec.ts` (25 tests): ControlValueAccessor write/change, parsing of typed text, min/max/filter validation, open/close/Escape/backdrop/openOnFocus/Alt+Down, toggle binding and disabled state, time interval stepping (5 and 15), 12 hour mode, date, datetime and month commit.
* Not verified: real browser rendering (visual check of the popup in light/dark/RTL), screen reader output.
