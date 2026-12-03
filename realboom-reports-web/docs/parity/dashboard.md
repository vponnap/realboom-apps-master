# Parity: dashboard (`home/` + `shared/dashboard-graph`)

Namespace for translations: `reports.dashboard.*` (AI-written, needs native-speaker review). Route `home`, screen key `reports.dashboard`, permission `view_reports_dashboard`.

| Piece | Status |
|---|---|
| `home.component` (+ `home.constants.ts`) | copied with mechanical Angular 21 changes (`standalone: false`); restyled (cards, panels and lists on the host theme variables, logical properties, responsive grid); translated; adapters used (`PostService`, `ToastService`, `RouPrivilegeAccessService`, `TranslateService`) |
| `dashboard-graph.component` (+ constants, helpers) | copied with mechanical changes (`standalone: false`, `opts?.` in the Apex label formatters for the apexcharts 8 types, filter lists moved to constants); restyled; chart titles translated; adapter used (`ThemeService.theme$`) |
| `dashboard-graph.service` | copied 1:1 except the three graph titles, which are now translation keys; sample labels already read `RealBoom` |
| ng-apexcharts / apexcharts | `NgApexchartsModule` is still the module (ng-apexcharts 3.2 / apexcharts 8); the `<apx-chart>` bindings compile unchanged |

## Deviations

1. Page banner ("Reports - Generic" block) removed: the host shows the page title.
2. `localObj`/`sessionObj` hand-off, `sessionStorage.redirectUrl`, `goBackToUAM()` and the commented "Back to UAM" button removed. The dead `insights` sample data, its interfaces (`Insight`, `RecentActivity`, `SystemReport`) and the commented "Quick insights" block were deleted (never rendered).
3. `localStorage.token` / `sessionStorage.token` read and the unused `HttpHeaders` in `getGraphsWithFilter` removed (the host adds the bearer).
4. The "Recent Activity" list calls the generated-reports search, which has its own privilege: the panel and the call are skipped without `REPORTS_GENERATED_QUERY` (the source had one privilege for the whole page); the distribution chart then takes the full row width.
5. Chart theme: `dark_mode` counts as dark (the source compared with `dark-theme` and never matched); the theme subscription is released on refresh/destroy.
6. Relative times ("3 minutes ago") and the status words ("Successfully"/"Failed") go through translation keys with separate singular/plural keys.
7. "NMS" (default delivery channel text) and report-format codes are shown as they are (not translated).

## API calls

| Source endpoint | New path (under `/api/v1/reports`) | Where | Privilege |
|---|---|---|---|
| POST `/stats/count` | same | `home.getLiveMetrics` | `dashboardQuery` |
| POST `/stats/active-products` | same | `home.getActiveProducts` | `dashboardQuery` |
| POST `/stats/analytics` | same | `dashboard-graph.getGraphsWithFilter` (two charts) | `dashboardQuery` |
| POST `/elastic-search/nestedsearch/reportsmetadata` | same | `home.getRecentActivities` | `generatedQuery` |

## Not verified / open items

- No browser: chart rendering with apexcharts 8, dark mode switching and RTL layout are untested.
- `stats/delivery-channel-performance` and the third chart (`DASHBOARD_CHANNEL_PERFORMANCE`) stay unused, as in the source (commented out).
