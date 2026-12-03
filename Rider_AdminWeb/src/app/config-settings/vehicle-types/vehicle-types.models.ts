/** Body class of a vehicle type (`config_vehicle_type.category`). */
export type VehicleCategory = 'TWO_WHEELER' | 'THREE_WHEELER' | 'FOUR_WHEELER';

/**
 * One vehicle type as returned by Rider_ConfigService `GET /config/vehicle-types` (VehicleTypeRequests.VehicleTypeView).
 * `availableInCity` is only set when the list was asked for one city.
 */
export interface VehicleTypeView {
  code: string;
  name: string;
  category: string;
  passengerCapacity: number;
  airConditioned: boolean;
  icon: string | null;
  sortOrder: number;
  /** On by default; a city switch can override it either way. */
  active: boolean;
  availableInCity: boolean | null;
  /** True for a type shared by every organization (only a platform admin changes it). */
  shared: boolean;
  createdBy: string | null;
  updatedBy: string | null;
  createdAt: string;
  updatedAt: string;
}

/** A city's explicit switch for one type (VehicleTypeRequests.CitySwitchView); a city without one follows `active`. */
export interface CitySwitchView {
  cityCode: string;
  enabled: boolean;
  updatedBy: string | null;
  updatedAt: string;
}

/** Body of `POST /config/vehicle-types`. */
export interface CreateVehicleTypeRequest {
  code: string;
  name: string;
  category: VehicleCategory;
  passengerCapacity: number;
  airConditioned: boolean;
  icon: string | null;
  sortOrder: number;
  active: boolean;
}

/** Body of `PATCH /config/vehicle-types/{code}`; the code and category never change. An empty `icon` clears it. */
export interface UpdateVehicleTypeRequest {
  name?: string;
  passengerCapacity?: number;
  airConditioned?: boolean;
  icon?: string;
  sortOrder?: number;
  active?: boolean;
}

/** Body of `PUT /config/vehicle-types/{code}/cities/{cityCode}`. */
export interface CitySwitchRequest {
  enabled: boolean;
}

/** What the type form holds. */
export interface VehicleTypeFormValue {
  code: string;
  name: string;
  category: VehicleCategory;
  passengerCapacity: number | null;
  airConditioned: boolean;
  icon: string;
  sortOrder: number | null;
  active: boolean;
}
