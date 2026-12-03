export interface VehicleDocMeta {
  key: string;
  labelKey: string;
  hasExpiry: boolean;
}

export const VEHICLE_DOCS: VehicleDocMeta[] = [
  { key: 'rc', labelKey: 'fleet.vehicleCreate.docLabels.rc', hasExpiry: false },
  { key: 'insurance', labelKey: 'fleet.vehicleCreate.docLabels.insurance', hasExpiry: true },
  { key: 'fitness', labelKey: 'fleet.vehicleCreate.docLabels.fitness', hasExpiry: true },
  { key: 'puc', labelKey: 'fleet.vehicleCreate.docLabels.puc', hasExpiry: true },
  { key: 'permit', labelKey: 'fleet.vehicleCreate.docLabels.permit', hasExpiry: true },
];

export const STEP_META = [
  { id: 1, labelKey: 'fleet.vehicleCreate.stepLabels.details', icon: 'bi-truck' },
  { id: 2, labelKey: 'fleet.vehicleCreate.stepLabels.documents', icon: 'bi-file-earmark-text-fill' },
  { id: 3, labelKey: 'fleet.vehicleCreate.stepLabels.complete', icon: 'bi-check-circle-fill' },
];

/** `value` is sent to the backend; `labelKey` is display only. */
export const VEHICLE_TYPE_OPTIONS = [
  { value: 'BIKE', labelKey: 'fleet.vehicleTypes.bike' },
  { value: 'AUTO', labelKey: 'fleet.vehicleTypes.auto' },
  { value: 'CAB_ECONOMY', labelKey: 'fleet.vehicleTypes.cabEconomy' },
  { value: 'CAB_PREMIUM', labelKey: 'fleet.vehicleTypes.cabPremium' },
  { value: 'BATTERY_CAB', labelKey: 'fleet.vehicleTypes.batteryCab' },
];
