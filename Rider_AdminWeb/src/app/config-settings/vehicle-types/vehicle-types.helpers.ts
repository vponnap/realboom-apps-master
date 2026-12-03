import { CitySwitchView, UpdateVehicleTypeRequest, VehicleTypeFormValue, VehicleTypeView } from './vehicle-types.models';

/**
 * Whether a type is available in a city: the city's explicit switch when it has one, otherwise the type's own
 * default (`active`). Mirrors VehicleTypeService in Rider_ConfigService.
 */
export function availableInCity(type: Pick<VehicleTypeView, 'active'>, switches: readonly CitySwitchView[], cityCode: string): boolean {
  const own = switches.find((s) => s.cityCode === cityCode);
  return own ? own.enabled : type.active;
}

/** True when the city has its own switch (so it no longer follows the type's default). */
export function hasCitySwitch(switches: readonly CitySwitchView[], cityCode: string): boolean {
  return switches.some((s) => s.cityCode === cityCode);
}

/** Types ordered as the apps show them: sort order, then name. */
export function sortVehicleTypes(types: readonly VehicleTypeView[]): VehicleTypeView[] {
  return [...types].sort((a, b) => a.sortOrder - b.sortOrder || a.name.localeCompare(b.name));
}

/** Client-side text filter on code and name (the endpoint has no search parameter). */
export function filterVehicleTypes(types: readonly VehicleTypeView[], query: string): VehicleTypeView[] {
  const q = query.trim().toLowerCase();
  if (!q) return [...types];
  return types.filter((t) => t.code.toLowerCase().includes(q) || t.name.toLowerCase().includes(q));
}

/** The fields of the form that differ from the saved type, as a PATCH body; empty when nothing changed. */
export function vehicleTypePatch(saved: VehicleTypeView, form: VehicleTypeFormValue): UpdateVehicleTypeRequest {
  const patch: UpdateVehicleTypeRequest = {};
  const name = form.name.trim();
  if (name !== saved.name) patch.name = name;
  if (form.passengerCapacity !== null && form.passengerCapacity !== saved.passengerCapacity) patch.passengerCapacity = form.passengerCapacity;
  if (form.airConditioned !== saved.airConditioned) patch.airConditioned = form.airConditioned;
  if (form.icon.trim() !== (saved.icon ?? '')) patch.icon = form.icon.trim();
  if (form.sortOrder !== null && form.sortOrder !== saved.sortOrder) patch.sortOrder = form.sortOrder;
  if (form.active !== saved.active) patch.active = form.active;
  return patch;
}
