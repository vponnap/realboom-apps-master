/** Path under which the food backend publishes its API (the backend itself serves it; Jenkins and nginx do not know it). */
export const FOOD_API_PATH = "/api/v1/food";

/** Origin of the site the API is reached through. The Docker build replaces it (build argument API_ORIGIN); this value is for local runs. */
const apiOrigin = "http://localhost:8080";

export const environment = { apiOrigin, apiUrl: `${apiOrigin}${FOOD_API_PATH}` };
