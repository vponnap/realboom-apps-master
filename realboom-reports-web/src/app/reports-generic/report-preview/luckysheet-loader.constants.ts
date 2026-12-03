/**
 * Luckysheet (spreadsheet viewer) is a framework-agnostic global build. The original app loaded it through
 * angular.json `scripts`/`styles`, which a federated remote cannot ship to the host page, so it is copied as an asset
 * (angular.json `assets`, input node_modules/luckysheet/dist -> output `luckysheet`) and added to the page the first
 * time a spreadsheet preview opens. Paths are relative to the folder the remote's chunks are served from.
 */
export const LUCKYSHEET_ASSET_DIR = 'luckysheet/';

/** Stylesheets, in load order. */
export const LUCKYSHEET_STYLES: readonly string[] = [
  'plugins/css/pluginsCss.css',
  'css/luckysheet.css',
];

/** Scripts, in load order (plugin.js defines jQuery and the plugins luckysheet.umd.js expects). */
export const LUCKYSHEET_SCRIPTS: readonly string[] = [
  'plugins/js/plugin.js',
  'luckysheet.umd.js',
];

/** Marker attribute on every element the loader adds, so they can be told apart from the host's own. */
export const LUCKYSHEET_ELEMENT_ATTRIBUTE = 'data-reports-luckysheet';
