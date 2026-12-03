import { VehicleCategory, VehicleTypeFormValue } from './vehicle-types.models';

/** Limits mirror VehicleTypeConstants in Rider_ConfigService. */
export const VEHICLE_TYPE_CAPACITY_MIN = 1;
export const VEHICLE_TYPE_CAPACITY_MAX = 20;
export const VEHICLE_TYPE_NAME_MAX = 60;
export const VEHICLE_TYPE_ICON_MAX = 40;
/** Upper case letters, digits and underscores, starting with a letter, 2 to 30 characters. */
export const VEHICLE_TYPE_CODE_PATTERN = /^[A-Z][A-Z0-9_]{1,29}$/;

/** The body classes a type can have, with the translation key of each label. */
export const VEHICLE_CATEGORIES: readonly { value: VehicleCategory; labelKey: string }[] = [
  { value: 'TWO_WHEELER', labelKey: 'adminConfigVehicleTypes.categories.TWO_WHEELER' },
  { value: 'THREE_WHEELER', labelKey: 'adminConfigVehicleTypes.categories.THREE_WHEELER' },
  { value: 'FOUR_WHEELER', labelKey: 'adminConfigVehicleTypes.categories.FOUR_WHEELER' },
];

/** Label keys by category code; an unknown code is shown as it is. */
export const VEHICLE_CATEGORY_LABEL_KEYS: Readonly<Record<string, string>> = Object.fromEntries(
  VEHICLE_CATEGORIES.map((c) => [c.value, c.labelKey]),
);

/** Columns of the list table (`rou-common-table`). */
export const VEHICLE_TYPE_TABLE_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'name', labelKey: 'adminConfigVehicleTypes.name' },
  { key: 'category', labelKey: 'adminConfigVehicleTypes.category' },
  { key: 'capacity', labelKey: 'adminConfigVehicleTypes.capacity' },
  { key: 'airConditioned', labelKey: 'adminConfigVehicleTypes.airConditioned' },
  { key: 'sortOrder', labelKey: 'adminConfigVehicleTypes.sortOrder' },
  { key: 'active', labelKey: 'adminConfigVehicleTypes.defaultStatus' },
];

/** Values of a new type's form. */
export const EMPTY_VEHICLE_TYPE_FORM: VehicleTypeFormValue = {
  code: '',
  name: '',
  category: 'FOUR_WHEELER',
  passengerCapacity: 4,
  airConditioned: false,
  icon: '',
  sortOrder: 0,
  active: true,
};
