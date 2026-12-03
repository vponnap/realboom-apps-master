/**
 * Rules checked by workspace-layout-guard.spec.ts: the wallet screens must keep the Rider_Web page structure and the one
 * spacing scale (shared/styles/_spacing.scss, used through the kit in _workspace-ui.scss).
 */

/** Folders whose templates are not portal screens (pre-auth login, standalone shell, dialogs, shared widgets). */
export const LAYOUT_GUARD_EXCLUDED_DIRS = ['src/app/auth/', 'src/app/layout/', 'src/app/core/', 'src/app/shared/'];

/** The shared style partials: the only scss allowed to define layout classes and breakpoints. */
export const LAYOUT_GUARD_STYLE_DIR = 'src/app/shared/styles/';

/** Markup that the redesign retired; a screen must use the kit / Rider_Web equivalent named in `use`. */
export const LAYOUT_GUARD_RETIRED_MARKUP: ReadonlyArray<{ name: string; pattern: RegExp; use: string }> = [
  { name: 'double page padding', pattern: /class="wk-page [^"]*\bpy-\d/, use: 'plain <div class="wk-page"> (the shell pads the page)' },
  { name: 'filter card', pattern: /\bwk-filters\b|\bwk-filter-row\b/, use: '<div class="list-filters"> with .input controls' },
  { name: 'bootstrap card', pattern: /class="card\b/, use: '.wk-panel or .table-surface' },
  { name: 'bootstrap alert', pattern: /class="alert alert-/, use: '.wk-note (--info | --warning | --success)' },
  { name: 'bootstrap grid form', pattern: /<form class="row\b/, use: '<form class="wk-form-grid">' },
];

/** A `.list-filters` bar's controls must be theme `.input` controls, like Rider_Web's lists. */
export const LAYOUT_GUARD_SMALL_CONTROLS = /class="form-(?:control|select)(?:-sm)?\b[^"]*"/;

/** A literal breakpoint in a screen's scss (use `@include wk.phone` or `wk.$bp-*` instead). */
export const LAYOUT_GUARD_LITERAL_MEDIA = /@media[^{]*\(\s*(?:max|min)-width:\s*\d/;

/** Variables the spacing scale must keep (screens and the kit reference them). */
export const LAYOUT_GUARD_SCALE_VARIABLES = [
  '$section-gap', '$note-gap', '$grid-gap', '$control-gap', '$filter-bar-gap', '$inline-gap',
  '$field-row-gap', '$field-col-gap', '$card-pad-block', '$card-pad-inline', '$card-pad-phone',
  '$touch-target', '$bp-phone', '$bp-tablet',
];
