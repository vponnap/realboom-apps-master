# AdminWeb UI kit (workspace look)

How every `Rider_AdminWeb` screen must look so it matches drivers, finance, support, rides, vendors, fleet,
fare-engine, analytics, notifications and audit, and therefore also `Rider_Web` (which hosts AdminWeb through
native federation). Read this before building or restyling a screen.

Reference screens: `src/app/drivers` (stat cards, tab toggle, search box, table, pager), `src/app/rides`
(filter card), `src/app/finance`, `src/app/support`. Working examples of the kit:
`src/app/train-admin/bookings`, `refunds`, `reconciliation`, `dashboard`, and `src/app/audit-events`.

## 1. How the styling is delivered

Two layers, both theme-token based:

1. **Global theme classes from `rou-shared-lib`** (`node_modules/rou-shared-lib/theme/styles.scss`). Loaded by
   AdminWeb and by Rider_Web, so they are always present. Use them as-is, do not redefine them:
   `btn btn-primary|btn-outline-secondary|btn-outline-primary|btn-danger` (+ `btn-sm`), `form-control`, `form-select`,
   `form-label`, `tab-toggle` / `tab-btn`, `table-surface` (+ `__header`, `__body`), `table-heading`, `table-frame`,
   `common-table`, `fleet-footer` / `table-summary` / `fleet-page-size` / `fleet-pagination`, `empty-state`,
   `app-state` (+ `--error`), `table-skeleton` + `skeleton-row`, `badge-success|warning|danger|info|gray`,
   `status-pill`, `role-chip`, `row-action-btn`, `user-cell` / `user-name` / `user-meta`, `modal-card`, `alert`.
2. **The workspace kit** `src/app/shared/styles/_workspace-ui.scss`: SCSS variables + mixins for what the global theme
   does not provide (stat cards, panels, toolbar/search, filter panel, chips, notes, sections, drawer, pager,
   states). It emits **no CSS by itself**. A screen pulls it into its own component stylesheet:

   ```scss
   @use '../../shared/styles/workspace-ui' as wk;   // adjust the relative path
   @include wk.kit;                                  // everything below except drawer / pager / state
   ```

   Why mixins and not a global stylesheet: AdminWeb's own global styles are not loaded when Rider_Web hosts it via
   federation, but component styles ship inside the component bundle, so they always apply. The cost is a few KB of CSS
   per screen. If a screen only needs a few blocks, include them individually (`@include wk.host; @include wk.tabs;`).

Rules for every screen: no hard-coded greys or hex colours (use the tokens below or the kit), no `Poppins`-only font,
no invented per-screen class sets that duplicate the kit, Bootstrap buttons only (`.ops-btn`/`.fn-*-btn` style
home-grown buttons are gone), and logical CSS properties so Arabic (RTL) works.

## 2. Tokens (CSS variables set per theme, light/dark/ocean/...)

| Purpose | Token | SCSS alias in the kit |
|---|---|---|
| Text / muted text | `--edu-ink`, `--edu-muted` | `wk.$ink`, `wk.$muted` |
| Card / panel surface, border | `--workspace-panel`, `--workspace-border` | `wk.$panel`, `wk.$border` |
| Soft surface (tab track, code block), soft border | `--theme-soft-surface`, `--theme-soft-border` | `wk.$soft-surface`, `wk.$soft-border` |
| Table head bg / text / row border / hover | `--theme-table-head`, `--theme-table-head-text`, `--theme-table-border`, `--theme-row-hover` | `wk.$table-head`..., `wk.$row-hover` |
| Highlight (icon tiles, hover) | `--theme-highlight-soft` | `wk.$highlight` |
| Inputs | `--field-bg`, `--field-text`, `--field-border`, `--field-placeholder`, `--field-focus-ring` | `wk.$field-*`, `wk.$focus-ring` |
| Status pills | `--theme-success-pill-bg/text`, `--theme-pending-pill-bg/text`, `--theme-failed-pill-bg/text` | via `wk.chip-tone(...)` |
| Danger text / soft bg | `--danger-text`, `--danger-soft` | `wk.$danger`, `wk.$danger-soft` |
| Brand green / accent gold | `--theme-hero-start` (fallback `#0B6E4F`), `--button-accent-start/end` (fallback `#D4A017` / `#A67D0E`) | `wk.$brand`, `wk.$accent`, `wk.$accent-end` |
| Shadows | `--theme-soft-shadow`; card shadow is brand tinted | `wk.$soft-shadow`, `wk.$card-shadow` |
| Font | `'Outfit', 'Poppins', sans-serif` | `wk.$font`, `wk.$mono` |

Use `var(--token, fallback)` in your own CSS; never copy a theme's literal colour. Existing screens still use the
`#0B6E4F` literal for brand accents; new code uses `wk.$brand` (same value in the default theme, follows the theme).

## 3. Page skeleton

```html
<div class="wk-page py-4">
  <app-page-header
    [kicker]="'adminXyz.page.kicker' | translate"
    [title]="'adminXyz.page.title' | translate"
    [subtitle]="'adminXyz.page.subtitle' | translate"
    [lastUpdated]="lastUpdated" [loading]="loading">
    <div actions class="wk-actions">
      <button type="button" class="btn btn-outline-secondary d-flex align-items-center gap-2" (click)="export()">
        <i class="bi bi-filetype-csv" aria-hidden="true"></i> {{ 'adminXyz.actions.export' | translate }}
      </button>
      <button type="button" class="btn btn-primary d-flex align-items-center gap-2" (click)="load()">
        <i class="bi bi-arrow-clockwise" aria-hidden="true"></i> {{ 'adminShared.buttons.refresh' | translate }}
      </button>
    </div>
  </app-page-header>

  <!-- 1. stat cards (optional)  2. toolbar (tabs + search)  3. filters (optional)  4. table-surface / panels -->
</div>
```

* Wrapper is always `wk-page py-4` (the layout already supplies the outer padding). `:host` is made
  `display:block; width:100%` by `wk.host` (included by `wk.kit`).
* `<app-page-header>` always gets **kicker + title + subtitle**, plus `[lastUpdated]`/`[loading]` when the screen
  loads data. The kicker is a short category word (`Operations`, `Train operations`, `Audit trail`...). The primary
  page action is `btn btn-primary`, secondary ones `btn btn-outline-secondary`, both in the `actions` slot.
* Kicker i18n keys follow the screen's namespace (`adminXyz.kicker` or `adminXyz.page.kicker`); add them through
  `i18n-fragments/<name>.<lang>.json` (all 7 languages) and `node scripts/merge-i18n-fragments.mjs`. Never edit
  `src/assets/i18n/*.json` by hand.

## 4. Stat cards (drivers `dr-stat-*`)

Mixin: `wk.stats` (in `wk.kit`).

```html
<div class="wk-stats">
  <div class="wk-stat">
    <div class="wk-stat__icon wk-stat__icon--blue"><i class="bi bi-person-badge-fill" aria-hidden="true"></i></div>
    <div class="wk-stat__body">
      <p class="wk-stat__label">{{ 'adminXyz.stats.total' | translate }}</p>
      <p class="wk-stat__value">{{ total | number }}</p>
      <span class="wk-stat__hint">{{ 'adminXyz.stats.totalHint' | translate }}</span>   <!-- optional -->
      <span class="wk-stat__delta wk-stat__delta--up">+4%</span>                          <!-- optional, --up|--down -->
    </div>
  </div>
</div>
```

Icon colours: `--blue`, `--green`, `--orange` (accent gold), `--purple`, `--red`, `--teal`. Show the grid only when there
is data (`*ngIf="!loading || rows.length"`), as drivers does. A data-driven example (icon + tone map from constants):
`train-admin/dashboard`.

## 5. Tab toggle (pill track)

Global classes `tab-toggle` / `tab-btn` (+ `.active`), augmented by `wk.tabs` (inline-flex icon+text, wrapping,
focus ring, count pill). Put it in a `wk-toolbar` next to the search box.

```html
<div class="wk-toolbar">
  <div class="tab-toggle" role="tablist">
    <button type="button" role="tab" class="tab-btn" *ngFor="let t of tabs"
            [class.active]="tab === t" [attr.aria-selected]="tab === t" (click)="select(t)">
      <i class="bi bi-clock-history" aria-hidden="true"></i> {{ label(t) }}
      <span class="wk-tab-count" *ngIf="counts[t] > 0">{{ counts[t] }}</span>          <!-- wk-tab-count--warn for alerts -->
    </button>
  </div>
  <div class="wk-search">
    <i class="bi bi-search wk-search__icon" aria-hidden="true"></i>
    <input type="search" class="form-control wk-search__input" [attr.aria-label]="'adminShared.fields.search' | translate"
           [placeholder]="'adminXyz.search.placeholder' | translate" [(ngModel)]="query" />
  </div>
</div>
```

`wk-search` is the RTL-safe search box (`inset-inline-start` / `padding-inline-start`). Do not use the old underline /
bordered tab lists or round "pill filter" buttons.

## 6. Filter bar

Two accepted shapes, both labelled with `wk-field__label` (11-12px uppercase muted):

```html
<!-- A. compact flex row (ops screens) -->
<div class="wk-filters">
  <div class="wk-filter-row">
    <label class="wk-field">
      <span class="wk-field__label">{{ 'adminXyz.filters.status' | translate }}</span>
      <select class="form-select form-select-sm" [(ngModel)]="status"> ... </select>
    </label>
    <label class="wk-field wk-field--grow"> ...search input... </label>
    <label class="wk-field wk-field--check">
      <input type="checkbox" class="form-check-input mt-0" [(ngModel)]="flag" />
      <span class="wk-field__label">{{ 'adminXyz.filters.flagged' | translate }}</span>
    </label>
    <button type="button" class="btn btn-outline-secondary btn-sm">{{ 'adminShared.buttons.reset' | translate }}</button>
  </div>
  <div class="wk-field__error mt-2" role="alert">...validation message...</div>
</div>

<!-- B. Bootstrap grid inside the same panel (many fields; rides style; see audit-filter-bar.html) -->
<form class="wk-filters"> <div class="wk-filters__head"><i class="bi bi-funnel-fill"></i><span>Filters</span></div>
  <div class="row g-3 align-items-end"> <div class="col-12 col-sm-6 col-lg-3">
    <label class="wk-field__label" for="x">...</label> <input id="x" class="form-control form-control-sm"> ...
```

Controls are plain Bootstrap `form-control` / `form-select` (`-sm` in filters); the global theme gives them the field
tokens and focus ring. Never style `<input>`/`<select>` by element in a screen.

## 7. Table

Global classes, wrapped in the `table-surface`:

```html
<div class="table-surface">
  <div class="table-surface__header">                        <!-- optional: heading + action -->
    <div class="table-heading"><h2>{{ 'adminXyz.table.title' | translate }}</h2></div>
  </div>
  <div class="table-surface__body">
    <app-loading-state *ngIf="loading && !rows.length"></app-loading-state>
    <app-error-state *ngIf="loadError" [message]="loadError" (retry)="load()"></app-error-state>
    <app-empty-state *ngIf="!loading && !loadError && !rows.length" [message]="'adminXyz.empty' | translate"></app-empty-state>

    <div class="table-frame" *ngIf="rows.length">
      <table class="table table-hover align-middle common-table mb-0">
        <thead><tr>
          <th>{{ 'adminXyz.columns.name' | translate }}</th>
          <th class="wk-num">{{ 'adminXyz.columns.amount' | translate }}</th>
          <th>{{ 'adminShared.table.actions' | translate }}</th>
        </tr></thead>
        <tbody>
          <tr *ngFor="let r of rows; trackBy: trackById" class="wk-row-link" tabindex="0" (click)="open(r)" (keydown.enter)="open(r)">
            <td><strong>{{ r.name }}</strong><span class="wk-sub wk-mono">{{ r.id }}</span></td>
            <td class="wk-num">{{ r.amount | currency: 'INR' : 'symbol' : '1.2-2' }}</td>
            <td (click)="$event.stopPropagation()">
              <div class="wk-actions wk-nowrap">
                <button type="button" class="btn btn-outline-secondary btn-sm">...</button>
                <button type="button" class="btn btn-primary btn-sm">...</button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <app-data-pager [page]="page" [pageSize]="pageSize" [total]="total" (pageChange)="..." (pageSizeChange)="..."></app-data-pager>
  </div>
</div>
```

Cell helpers from `wk.table-utils`: `wk-num` (end-aligned tabular numbers), `wk-mono`, `wk-sub` (secondary line),
`wk-clip` (ellipsis), `wk-nowrap`, `wk-wrap`, `wk-row-link` (clickable row, add `tabindex="0"` + `keydown.enter`),
`wk-sort` (button inside a sortable `<th>`; set `aria-sort` on the `<th>`). Skeleton rows: `<div class="table-skeleton">
<div class="skeleton-row" *ngFor="..."></div></div>`.

Pagination: **server paged lists use `<app-data-pager>`** (restyled to the same look as the global footer).
Screens that need numbered pages use the global footer markup exactly as drivers does
(`fleet-footer`, `table-summary`, `fleet-page-size`, `fleet-pagination`, see `audit-events.html`); add the
`wk-dir-icon` class to the chevron icons so they mirror in RTL (see `audit-events.scss`).

## 8. Chips, badges, notes

* **Status**: `<app-status-badge [tone]="tone" [label]="label">` (`success|warning|danger|info|neutral`) or in plain
  markup `<span class="wk-chip wk-chip--success">`. Modifiers: `--success --warning --danger --info --neutral --brand`,
  `--mono`. Existing global `badge-*` / `status-pill` remain valid for the older screens. Tones come from the screen's
  constants map via `statusTone(map, code)`; labels are translated or fall back to the raw code.
* **Banner / notice**: `<div class="wk-note [wk-note--warning|--danger|--success]"><i class="bi bi-info-circle-fill"></i> text</div>`.
* **Inline text**: `wk-hint` (muted help text), `wk-error` (inline error), `wk-field__error` (under a field).

## 9. Buttons

Always Bootstrap through the global theme: primary action `btn btn-primary`, secondary `btn btn-outline-secondary`,
brand outline `btn btn-outline-primary`, destructive `btn btn-danger`, in tables/drawers/filters add `btn-sm`.
Icon + label: `class="btn btn-primary d-flex align-items-center gap-2"` with `<i class="bi ..." aria-hidden="true">`.
Icon-only row action: global `row-action-btn` (with `aria-label`). Button rows: `wk-actions`.

## 10. Forms and fields (dialogs, drawers)

`<label class="form-label">` + `form-control` / `form-select` / `form-check-input`; helper text `wk-hint`; errors
`wk-field__error` or Bootstrap `invalid-feedback`. Dialogs use the global `modal-card` look (`AppDialogService`
dialogs already do); confirmations go through `AppDialogService`, toasts through `NotificationService`.

## 11. Drawer / side panel

Use `<app-side-drawer [open] [title] [subtitle] [width] (closed)>` (restyled with `wk.drawer`: panel surface,
brand-tinted shadow, logical edge so it opens on the left in RTL, Escape/backdrop close). Body content is built from:

```html
<section class="wk-section">
  <h4 class="wk-section__title"><i class="bi bi-info-circle" aria-hidden="true"></i> {{ 'adminXyz.sections.details' | translate }}</h4>
  <app-key-value-list [items]="rows"></app-key-value-list>
</section>
<pre class="wk-pre">{{ json }}</pre>
<ng-container drawer-footer> <button class="btn btn-primary btn-sm">...</button> </ng-container>
```

A screen that needs a custom drawer (see `audit-event-drawer`) includes `@include wk.drawer;` and uses the same
`drawer__*` class names.

## 12. Loading, empty and error states

Components (`SharedUiModule`): `<app-loading-state>`, `<app-empty-state [message] [icon]>`,
`<app-error-state [message] (retry)>`. They render the global `app-state` dashed block with an icon tile; error uses
the danger tile and a Retry button. Whole-card replacements may use the global markup directly
(`app-state app-state--error` / `empty-state`) as drivers does. Never show a bare "Loading..." paragraph.

## 13. Panels (non-table content)

```html
<section class="wk-panel">
  <header class="wk-panel__head">
    <h3 class="wk-panel__title"><i class="bi bi-graph-up" aria-hidden="true"></i> {{ 'adminXyz.chart.title' | translate }}</h3>
    <div class="tab-toggle">...</div>
  </header>
  ...content...
</section>
```

`wk-panel` = 16px radius, `--workspace-panel` surface, soft green shadow; `wk-panel--flush` removes padding.
`wk-strip` / `wk-strip__item` is the label-over-value status row (`train-admin/reconciliation`).
Charts: SVG/inline colours must come from tokens (`--theme-hero-start`, `--edu-muted`, `--workspace-panel`);
data-series colours that carry meaning (success/failure) may stay as constants.

## 14. Spacing, responsive, RTL, dark mode

* Page rhythm: header margin 1.5rem (built into the page header), `wk-stats` 1.5rem below, `wk-toolbar` 1.5rem below,
  `wk-filters` / `wk-panel` / `wk-note` 1rem below, grids `gap: 1rem`.
* Radii: panels/stat cards 16px, table surface 20px, filters/notes 12px, inputs/buttons 10px, pills full.
* Responsive: the toolbar and filter rows wrap (`flex-wrap`); `table-frame` scrolls horizontally; stat grid is
  `repeat(auto-fill, minmax(210px, 1fr))`; at <=900px the global `table-surface` paddings shrink. Do not set fixed widths
  on page content.
* RTL (Arabic sets `dir="rtl"` on `<html>`): use `margin-inline`, `padding-inline`, `inset-inline-*`,
  `text-align: start|end`, `border-inline-*`, never `left/right`. Direction icons (chevrons, arrows) get `wk-dir-icon`
  plus `:host-context([dir='rtl']) .wk-dir-icon { display:inline-block; transform: scaleX(-1); }`. Code, ids, URLs and
  chart time axes stay LTR (`direction: ltr`).
* Dark and other themes: only theme variables. If a colour must be fixed (status gradients), mix it with a token:
  `color-mix(in srgb, #0284c7 72%, var(--edu-ink))`. Do not use `#fff`, `#f8fafc`, `rgba(0,0,0,.05)` and friends for
  surfaces or text. `prefers-reduced-motion` is respected by `wk-stat`.
* Accessibility: keep `role`/`aria-*` on tabs, dialogs, `aria-label` on icon-only buttons and search inputs,
  `aria-hidden="true"` on decorative icons, visible focus (`wk.focus-ring`).

## 15. Catalogue

Mixins in `shared/styles/_workspace-ui.scss` (`@use ... as wk`):

| Mixin | Emits |
|---|---|
| `wk.kit` | all of: `host page stats panel toolbar tabs filters table-utils chips notes text-utils status-strip section` |
| `wk.host` | `:host` block / full width / font |
| `wk.page` | `.wk-page` |
| `wk.stats` | `.wk-stats .wk-stat .wk-stat__icon[--blue\|green\|orange\|purple\|red\|teal] .wk-stat__body .wk-stat__label .wk-stat__value .wk-stat__hint .wk-stat__delta[--up\|down]` |
| `wk.panel` | `.wk-panel[--flush] .wk-panel__head .wk-panel__title` |
| `wk.toolbar` | `.wk-toolbar .wk-search .wk-search__icon .wk-search__input` |
| `wk.tabs` | tab-toggle augmentation + `.wk-tab-count[--warn]` |
| `wk.filters` | `.wk-filters .wk-filters__head .wk-filter-row .wk-field[--grow\|--check] .wk-field__label .wk-field__error` |
| `wk.table-utils` | `.wk-num .wk-mono .wk-sub .wk-clip .wk-nowrap .wk-wrap .wk-row-link .wk-sort` |
| `wk.chips` | `.wk-chip[--success\|warning\|danger\|info\|brand\|neutral\|mono]` |
| `wk.notes` | `.wk-note[--warning\|danger\|success]` |
| `wk.text-utils` | `.wk-hint .wk-error .wk-actions .wk-inline-check` |
| `wk.status-strip` | `.wk-strip .wk-strip__item` |
| `wk.section` | `.wk-section .wk-section__title .wk-pre` |
| `wk.drawer($z: 1050)` | `.drawer__backdrop .drawer .drawer__header/title/subtitle/close/body/footer` (not in `kit`) |
| `wk.pager` | `.pager .pager__controls .pager__size .pager__btn .pager__page` (used by `app-data-pager`; not in `kit`) |
| `wk.state` | `.state[--loading\|--error] .state__body` (used by the view-state components; not in `kit`) |
| helpers | `wk.chip-tone($tone)`, `wk.focus-ring`, `wk.panel-surface`, variables listed in section 2 |

Shared components (`SharedUiModule`, `src/app/shared/ui`): `app-status-badge`, `app-data-pager`, `app-side-drawer`,
`app-key-value-list`, `app-loading-state`, `app-empty-state`, `app-error-state`, `app-screen-placeholder`. Their class
names (`.status-badge`, `.pager`, `.drawer*`, `.kv*`, `.state*`) are covered by specs; keep them.

## 16. Checklist for a restyled screen

- [ ] `wk-page py-4` wrapper, `<app-page-header>` with kicker/title/subtitle (kicker key added to all 7 languages).
- [ ] `@use '.../shared/styles/workspace-ui' as wk; @include wk.kit;` and no screen-local colours/greys/fonts.
- [ ] Buttons are Bootstrap (`btn ...`); tabs are `tab-toggle`; tables are `table-surface` + `common-table`.
- [ ] Loading / empty / error through the shared state components; pagination through `app-data-pager` or the global footer.
- [ ] Logical properties only; direction icons mirrored; renders in dark theme and Arabic.
- [ ] Specs still pass (`npx ng test --watch=false --include <folder>`), `npx ng build --configuration production` passes.
