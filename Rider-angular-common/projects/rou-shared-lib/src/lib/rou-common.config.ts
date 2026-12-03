import { InjectionToken } from '@angular/core';
import { RouImageCropper } from './rou-common.models';

/** What a consuming app supplies through RouSharedLibModule.forRoot({...}). */
export interface RouSharedLibConfig {
  /** Rider_ApiGateway base, e.g. 'http://host:8999/api'. DMS and UAM are reached through it
   *  (DMS only trusts gateway-injected identity headers, so it is never called directly). */
  gatewayUrl: string;
  /** Rider_AdminAPI base used for the vendor / vehicle lookups, e.g. 'http://host:9005/api/v1'
   *  (direct) or '<gatewayUrl>/v1/admin' (via the gateway's admin route). */
  adminApiUrl: string;
  /** Id of the signed-in user -- the default DMS ownerId for uploads. */
  currentUserId: () => string | null | undefined;
}

export const ROU_CONFIG = new InjectionToken<RouSharedLibConfig>('ROU_CONFIG');

/** Resolved endpoint bases derived from the config. */
export function rouUrls(config: RouSharedLibConfig) {
  const gateway = config.gatewayUrl.replace(/\/+$/, '');
  return {
    /** gateway dms-api route: /api/v1/dms/** -> Rider_DMS /api/v1/** */
    dms: `${gateway}/v1/dms/documents`,
    /** gateway uam-api route: /api/v1/uam/** -> Rider_UAM /api/v1/uam/** */
    uam: `${gateway}/v1/uam`,
    /** gateway search-api route: /api/v1/search/** -> Rider_SearchAPI; the index's getall API is /elastic/{model}/getall */
    search: `${gateway}/v1/search`,
    admin: config.adminApiUrl.replace(/\/+$/, ''),
  };
}

/** Mirrors Rider_DMS DocumentValidationService defaults (allowed extensions, 10 MB max). The
 *  gateway caps the whole multipart body at 10 MB too, so the client stays just under it. */
export const ROU_DMS_ACCEPT = '.pdf,.png,.jpg,.jpeg,.webp,.doc,.docx,.xls,.xlsx,.csv,.txt';
export const ROU_DMS_MAX_SIZE_MB = 9.9;

/** Optional: an app that bundles an image cropper provides this; rou-doc-upload's enableCrop
 *  is a no-op without it. */
export const ROU_IMAGE_CROPPER = new InjectionToken<RouImageCropper>('ROU_IMAGE_CROPPER');
