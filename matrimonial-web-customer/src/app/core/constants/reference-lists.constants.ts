/** Matrimony API call (below `matrimonyApiUrl`) that lists the reference values of a category; public, so the sign-up form can read it. */
export const PUBLIC_OPTIONS_PATH = '/config/public-options';

/** Biggest page asked for (the cities list is the longest). */
export const PUBLIC_OPTIONS_PAGE_SIZE = 1000;

/** Form and filter fields drawn as a searchable drop-down over a reference list, by field key. The value stays the plain name. */
export const REFERENCE_CATEGORY_BY_FIELD: Readonly<Record<string, string>> = {
  state: 'STATE',
  city: 'CITY',
  community: 'COMMUNITY',
  religion: 'RELIGION',
  motherTongue: 'MOTHER_TONGUE',
  gothram: 'GOTHRAM',
  nakshatra: 'NAKSHATRA',
  education: 'EDUCATION',
  profession: 'PROFESSION',
  country: 'COUNTRY',
};

/** A state follows the country, a city follows the state: the child answer is cleared when its parent is changed by hand. */
export const GEO_PARENT_FIELD: Readonly<Record<string, string>> = { state: 'country', city: 'state' };
