/** UAM endpoint that returns the display details of several users at once (`?ids=a,b`). */
export const USER_LOOKUP_PATH = '/uam/users/batch';
/** The endpoint accepts at most 100 ids per call. */
export const USER_LOOKUP_CHUNK = 100;
