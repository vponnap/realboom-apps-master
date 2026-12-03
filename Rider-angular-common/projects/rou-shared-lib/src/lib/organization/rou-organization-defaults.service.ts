import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { RouSharedLibConfig, ROU_CONFIG, rouUrls } from '../rou-common.config';
import { RouCommonResponse } from '../rou-common.models';
import { RouAppSetting } from '../ui/rou-app-setting';
import { ROU_ACCESS_TOKEN_KEY, ROU_MY_ORGANIZATIONS_PATH } from './rou-organization-defaults.constants';
import { rouTenantIdFromToken } from './rou-organization-defaults.helpers';

/** The regional settings of one organization the account belongs to, as UAM lists them. */
export interface RouOrganizationRegional {
  tenantId: string;
  currency?: string | null;
  country?: string | null;
  timeZone?: string | null;
  defaultLanguage?: string | null;
}

/**
 * The current organization's currency and country for an app that has no organization context of its own (a federated
 * remote such as Rider_AdminWeb). The first read starts one request for the account's organizations; until it answers, and
 * when it fails, the reads give null and the app's own default is used. The organization is the access token's.
 */
@Injectable({ providedIn: 'root' })
export class RouOrganizationDefaultsService {
  private readonly http = inject(HttpClient);
  private readonly config: RouSharedLibConfig | null = inject(ROU_CONFIG, { optional: true });
  private organizations: RouOrganizationRegional[] | null = null;
  private requested = false;

  currency(): string | null {
    return this.current()?.currency || null;
  }

  country(): string | null {
    return this.current()?.country || null;
  }

  private current(): RouOrganizationRegional | null {
    this.load();
    const tenantId = rouTenantIdFromToken(this.token());
    return this.organizations?.find((o) => o.tenantId === tenantId) ?? null;
  }

  private load(): void {
    if (this.requested || !this.config || !this.token()) return;
    this.requested = true;
    this.http.get<RouCommonResponse<RouOrganizationRegional[]>>(`${rouUrls(this.config).uam}${ROU_MY_ORGANIZATIONS_PATH}`).subscribe({
      next: (res) => (this.organizations = res?.responseObject ?? []),
      error: () => (this.organizations = []),
    });
  }

  private token(): string | null {
    try {
      return localStorage.getItem(ROU_ACCESS_TOKEN_KEY);
    } catch {
      return null;
    }
  }
}

/** Provider factory: amount fields start on the current organization's currency, else `fallback`. */
export function rouOrganizationCurrency(fallback: string): () => RouAppSetting {
  return () => {
    const organizations = inject(RouOrganizationDefaultsService);
    return () => organizations.currency() ?? fallback;
  };
}

/** Provider factory: phone numbers default to the current organization's country, else `fallback`. */
export function rouOrganizationCountry(fallback: string): () => RouAppSetting {
  return () => {
    const organizations = inject(RouOrganizationDefaultsService);
    return () => organizations.country() ?? fallback;
  };
}
