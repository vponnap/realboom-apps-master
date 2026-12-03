import { environment } from '../../../environments/environment';

/** Rider_ReportService through the gateway (`<host>/api/v1/reports`). Every endpoint of APIPath is appended to this. */
export const REPORTS_BASE_URL = environment.reportsApiUrl;

/** The platform's search service through the gateway (`<host>/api/v1/search`): the list screens read their records there. */
export const SEARCH_BASE_URL = REPORTS_BASE_URL.replace(/\/reports\/?$/, '/search');
