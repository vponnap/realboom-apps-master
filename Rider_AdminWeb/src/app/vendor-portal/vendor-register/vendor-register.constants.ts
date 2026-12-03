/**
 * Config for the vendor registration wizard. Labels are `adminVendorPortal.*` translation keys
 * (see src/assets/i18n/{lang}.json). Vehicle `value`s are sent to the backend as-is.
 */

export interface VehicleTypeOption {
  value: string;
  labelKey: string;
}

export interface RegisterStep {
  id: string;
  titleKey: string;
  icon: string;
}

export const VEHICLE_TYPES: ReadonlyArray<VehicleTypeOption> = [
  { value: 'Bike', labelKey: 'adminVendorPortal.register.vehicleTypes.bike' },
  { value: 'Auto', labelKey: 'adminVendorPortal.register.vehicleTypes.auto' },
  { value: 'Cab Economy', labelKey: 'adminVendorPortal.register.vehicleTypes.cabEconomy' },
  { value: 'Cab Premium', labelKey: 'adminVendorPortal.register.vehicleTypes.cabPremium' },
  { value: 'Battery Cab', labelKey: 'adminVendorPortal.register.vehicleTypes.batteryCab' },
];

export const GST_REGEX = /^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z]{1}[1-9A-Z]{1}Z[0-9A-Z]{1}$/i;

export const REGISTER_STEPS: ReadonlyArray<RegisterStep> = [
  { id: 'business', titleKey: 'adminVendorPortal.steps.business', icon: 'bi-building' },
  { id: 'tax', titleKey: 'adminVendorPortal.steps.tax', icon: 'bi-file-text' },
  { id: 'fleet', titleKey: 'adminVendorPortal.steps.fleet', icon: 'bi-truck' },
  { id: 'bank', titleKey: 'adminVendorPortal.steps.bank', icon: 'bi-credit-card' },
];
