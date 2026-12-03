import { Injectable, inject } from '@angular/core';
import { RouTimezoneService } from 'rou-shared-lib';
import { DocumentUrlService } from '../shared/services/document-url-service';
import { KeyValueItem, StatusTone, statusTone } from '../shared/ui/ui.constants';
import {
  BGV_STATUS_LABEL_KEYS,
  BGV_STATUS_TONES,
  DOC_STATUS_LABEL_KEYS,
  DOC_TYPE_LABEL_KEYS,
  DRIVER_NO_VALUE,
  DRIVER_STATUS_LABEL_KEYS,
  DRIVER_STATUS_TONES,
} from './drivers.constants';
import { Driver, DriverDetail, DocumentInfo } from './drivers.models';
import { formatAdminDateTime } from '../shared/utils/admin-date.helpers';

/**
 * How a driver is shown and how the API's driver payloads are normalised, shared by the drivers list and the driver
 * page. Pure presentation: no HTTP, no state.
 */
@Injectable({ providedIn: 'root' })
export class DriversViewService {
  private readonly rouTimezone = inject(RouTimezoneService);
  private readonly documentUrl = inject(DocumentUrlService);

  name(driver: Driver | null | undefined): string {
    return driver?.fullName || driver?.name || DRIVER_NO_VALUE;
  }

  phone(driver: Driver | null | undefined): string {
    return driver?.phoneNumber || driver?.phone_number || driver?.phone || DRIVER_NO_VALUE;
  }

  vehicleType(driver: Driver | null | undefined): string {
    return driver?.preferredVehicleType || driver?.vehicle_type || DRIVER_NO_VALUE;
  }

  vehicleNumber(driver: Driver | null | undefined): string {
    return driver?.vehicle_number || driver?.currentVehicleId || DRIVER_NO_VALUE;
  }

  vendor(driver: Driver | null | undefined): string {
    return driver?.vendor_name || driver?.vendorName || driver?.vendor_id || driver?.vendorId || DRIVER_NO_VALUE;
  }

  /** Two-letter initials for an avatar circle; '?' when there is no name. */
  initials(driver: Driver | null | undefined): string {
    const parts = (driver?.fullName || driver?.name || '').trim().split(/\s+/).filter(Boolean);
    if (parts.length === 0) return '?';
    const second = parts.length > 1 ? parts[parts.length - 1].charAt(0) : '';
    return (parts[0].charAt(0) + second).toUpperCase();
  }

  tone(status: string | null | undefined): StatusTone {
    return statusTone(DRIVER_STATUS_TONES, (status ?? '').toUpperCase());
  }

  /** Translation key for a driver/KYC status code, or null when the code has no display key. */
  statusKey(status: string | undefined): string | null {
    return DRIVER_STATUS_LABEL_KEYS[(status ?? '').toUpperCase()] ?? null;
  }

  /** Readable form of a status code that has no display key. */
  formatStatus(status: string | undefined): string {
    return (status ?? '').replace(/_/g, ' ').toLowerCase() || DRIVER_NO_VALUE;
  }

  bgvKey(status: string | undefined): string | null {
    return BGV_STATUS_LABEL_KEYS[(status || 'pending').toLowerCase()] ?? null;
  }

  bgvTone(status: string | undefined): StatusTone {
    return BGV_STATUS_TONES[(status ?? '').toLowerCase()] ?? 'warning';
  }

  docStatusKey(status: string | undefined): string | null {
    return DOC_STATUS_LABEL_KEYS[(status || 'pending').toLowerCase()] ?? null;
  }

  docTypeKey(key: string): string | null {
    return DOC_TYPE_LABEL_KEYS[(key ?? '').trim().toLowerCase().replace(/[\s-]+/g, '_')] ?? null;
  }

  formatDocLabel(key: string): string {
    return key.replace(/_/g, ' ');
  }

  formatDate(value: string | null | undefined): string {
    return value ? formatAdminDateTime(this.rouTimezone, value) : DRIVER_NO_VALUE;
  }

  /** The profile rows of the driver page. */
  profileItems(driver: Driver | null | undefined, detail: DriverDetail | null): KeyValueItem[] {
    return [
      { labelKey: 'adminDrivers.detail.fields.name', value: this.name(driver) },
      { labelKey: 'adminDrivers.detail.fields.phone', value: this.phone(driver), mono: true },
      { labelKey: 'adminDrivers.detail.fields.email', value: driver?.email },
      { labelKey: 'adminDrivers.detail.fields.city', value: driver?.city },
      { labelKey: 'adminDrivers.detail.fields.kycStatus', value: detail?.kyc_status || driver?.kyc_status || driver?.status },
      { labelKey: 'adminDrivers.detail.fields.driverId', value: driver?.id ?? driver?.driver_id, mono: true, copyable: true },
    ];
  }

  vehicleItems(driver: Driver | null | undefined, detail: DriverDetail | null): KeyValueItem[] {
    return [
      { labelKey: 'adminDrivers.detail.fields.vehicleType', value: detail?.vehicle_type || this.vehicleType(driver) },
      { labelKey: 'adminDrivers.detail.fields.vehicleNumber', value: detail?.vehicle_number || this.vehicleNumber(driver), mono: true },
      { labelKey: 'adminDrivers.detail.fields.vendor', value: this.vendor(driver), mono: true },
    ];
  }

  statItems(driver: Driver | null | undefined): KeyValueItem[] {
    return [
      { labelKey: 'adminDrivers.detail.fields.totalRides', value: driver?.totalRides },
      { labelKey: 'adminDrivers.detail.fields.rating', value: driver?.rating },
      { labelKey: 'adminDrivers.detail.fields.registered', value: this.formatDate(driver?.createdAt ?? driver?.created_at) },
    ];
  }

  normalizeDriver(driver: Driver): Driver {
    return {
      ...driver,
      vendor_id: driver.vendor_id || driver.vendorId || '',
      vendor_name: driver.vendor_name || driver.vendorName || '',
      status: (driver.status || '').toUpperCase(),
    };
  }

  normalizeDriverDetail(detail: DriverDetail | Driver): DriverDetail {
    const possibleDetail = detail as DriverDetail;
    if (possibleDetail.driver) {
      const normalizedDriver = this.normalizeDriver(possibleDetail.driver);
      return {
        ...possibleDetail,
        driver: normalizedDriver,
        documents: this.normalizeDocuments(possibleDetail.documents ?? normalizedDriver.documents ?? {}),
      };
    }
    const driver = this.normalizeDriver(detail as Driver);
    return {
      driver,
      documents: this.normalizeDocuments(driver.documents ?? {}),
      phone_number: this.phone(driver),
      kyc_status: driver.kyc_status || driver.status,
      vehicle_type: this.vehicleType(driver),
      vehicle_number: this.vehicleNumber(driver),
    };
  }

  normalizeDocuments(documents: unknown): Record<string, DocumentInfo> {
    if (Array.isArray(documents)) {
      return documents.reduce((acc: Record<string, DocumentInfo>, doc: Record<string, string | undefined>) => {
        const key = this.documentKey(doc?.['documentType'] || doc?.['doc_type'] || 'document');
        acc[key] = {
          uploaded: true,
          status: doc?.['status'] || 'uploaded',
          url: this.documentUrl.resolve(doc?.['documentUrl'] || doc?.['url']),
          preview_url: this.documentUrl.resolve(doc?.['preview_url'] || doc?.['documentUrl'] || doc?.['url']),
          storage_url: this.documentUrl.resolve(doc?.['storage_url'] || doc?.['documentUrl'] || doc?.['url']),
        };
        return acc;
      }, {});
    }
    return Object.entries((documents ?? {}) as Record<string, DocumentInfo>).reduce(
      (acc: Record<string, DocumentInfo>, [key, doc]) => {
        acc[key] = {
          ...doc,
          url: this.documentUrl.resolve(doc?.url),
          preview_url: this.documentUrl.resolve(doc?.preview_url),
          storage_url: this.documentUrl.resolve(doc?.storage_url),
        };
        return acc;
      },
      {},
    );
  }

  private documentKey(value: string): string {
    return (value || 'document').toLowerCase().replace(/_front$/, '').replace(/_book$/, '').replace(/_/g, ' ');
  }
}
