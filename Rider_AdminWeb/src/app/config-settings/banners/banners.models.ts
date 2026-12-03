/** Banner as returned by Rider_ConfigService (BannerDtos.BannerView). Instants are ISO-8601 strings. */
export interface BannerView {
  id: number;
  title: string;
  imageUrl: string;
  linkUrl: string | null;
  audience: string;
  cityCode: string | null;
  language: string | null;
  startsAt: string | null;
  endsAt: string | null;
  displayOrder: number;
  active: boolean;
  createdBy: string | null;
  updatedBy: string | null;
  createdAt: string;
  updatedAt: string;
}

/** Body of `POST /config/banners` and `PUT /config/banners/{id}` (update replaces every field). */
export interface BannerRequest {
  title: string;
  imageUrl: string;
  linkUrl?: string;
  audience?: string;
  cityCode?: string;
  language?: string;
  startsAt?: string;
  endsAt?: string;
  displayOrder?: number;
  active?: boolean;
}

/** List filter; empty strings and null mean "not filtered". */
export interface BannerFilter {
  q: string;
  audience: string;
  cityCode: string;
  language: string;
  active: boolean | null;
}

/** Raw values of the form (dates are `datetime-local` strings in the browser's zone). */
export interface BannerFormValue {
  title: string;
  imageUrl: string;
  linkUrl: string;
  audience: string;
  cityCode: string;
  language: string;
  startsAt: string;
  endsAt: string;
  displayOrder: number | null;
  active: boolean;
}
