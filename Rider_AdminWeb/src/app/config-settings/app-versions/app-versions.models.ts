/** App-version row as returned by Rider_ConfigService (AppVersionDtos.AppVersionView). */
export interface AppVersionView {
  id: number;
  app: string;
  platform: string;
  minVersion: string;
  latestVersion: string;
  forceUpdate: boolean;
  message: string | null;
  cityCode: string | null;
  active: boolean;
  createdBy: string | null;
  updatedBy: string | null;
  createdAt: string;
  updatedAt: string;
}

/** Body of `POST /config/app-versions` and `PUT /config/app-versions/{id}` (update replaces every field). */
export interface AppVersionRequest {
  app: string;
  platform: string;
  minVersion: string;
  latestVersion: string;
  forceUpdate?: boolean;
  message?: string;
  cityCode?: string;
  active?: boolean;
}

export interface AppVersionFilter {
  app: string;
  platform: string;
  cityCode: string;
  active: boolean | null;
}

export interface AppVersionFormValue {
  app: string;
  platform: string;
  minVersion: string;
  latestVersion: string;
  forceUpdate: boolean;
  message: string;
  cityCode: string;
  active: boolean;
}
