import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { CONFIG_VEHICLE_TYPES_URL } from '../../shared/constants/service-urls.constants';
import { EnvelopeHttpService } from '../../shared/services/envelope-http.service';
import {
  CitySwitchRequest,
  CitySwitchView,
  CreateVehicleTypeRequest,
  UpdateVehicleTypeRequest,
  VehicleTypeView,
} from './vehicle-types.models';

/** Rider_ConfigService vehicle-type catalogue (`/config/vehicle-types`; each call needs its own CONFIG_VEHICLE_TYPE_* privilege). */
@Injectable({ providedIn: 'root' })
export class ConfigVehicleTypesService {
  private readonly api = inject(EnvelopeHttpService);

  /** The service answers a plain array; with a city each row says whether the type is available there. */
  list(cityCode?: string, availableOnly = false): Observable<VehicleTypeView[]> {
    return this.api.get<VehicleTypeView[]>('config', CONFIG_VEHICLE_TYPES_URL, {
      cityCode: cityCode || undefined,
      availableOnly: availableOnly ? true : undefined,
    });
  }

  /** Code upper-cased and text trimmed; an empty icon is not sent. */
  create(request: CreateVehicleTypeRequest): Observable<VehicleTypeView> {
    const body: CreateVehicleTypeRequest = {
      ...request,
      code: request.code.trim().toUpperCase(),
      name: request.name.trim(),
      icon: request.icon?.trim() ? request.icon.trim() : null,
    };
    return this.api.post<VehicleTypeView, CreateVehicleTypeRequest>('config', CONFIG_VEHICLE_TYPES_URL, body);
  }

  update(code: string, patch: UpdateVehicleTypeRequest): Observable<VehicleTypeView> {
    return this.api.patch<VehicleTypeView, UpdateVehicleTypeRequest>('config', this.url(code), patch);
  }

  /** Switches the type off by default; a city with an explicit "on" keeps it. */
  deactivate(code: string): Observable<VehicleTypeView> {
    return this.api.patch<VehicleTypeView>('config', `${this.url(code)}/deactivate`);
  }

  activate(code: string): Observable<VehicleTypeView> {
    return this.update(code, { active: true });
  }

  /** The cities that have their own switch for the type. */
  citySwitches(code: string): Observable<CitySwitchView[]> {
    return this.api.get<CitySwitchView[]>('config', `${this.url(code)}/cities`);
  }

  setCitySwitch(code: string, cityCode: string, enabled: boolean): Observable<CitySwitchView> {
    return this.api.put<CitySwitchView, CitySwitchRequest>('config', `${this.url(code)}/cities/${encodeURIComponent(cityCode)}`, { enabled });
  }

  private url(code: string): string {
    return `${CONFIG_VEHICLE_TYPES_URL}/${encodeURIComponent(code)}`;
  }
}
