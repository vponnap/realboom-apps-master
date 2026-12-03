import { environment } from "./environment";

/** True for a call to the food API. The console's interceptors act on these calls only, never on the host page's own requests. */
export function isFoodApiRequest(url: string): boolean {
  return url.startsWith(environment.apiUrl);
}
