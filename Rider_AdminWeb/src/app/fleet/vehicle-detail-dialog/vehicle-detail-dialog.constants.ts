// `category` is the Rider_DMS category the create dialog files each document under
// (vehicle-<key>, owner = vehicle id); `expiryField` is the vehicle's own expiry column.
export const VEHICLE_DOC_TYPES = [
  { type: 'RC_BOOK', labelKey: 'fleet.vehicleDetail.documents.types.rcBook', hasExpiry: false, category: 'vehicle-rc', expiryField: null },
  { type: 'INSURANCE', labelKey: 'fleet.vehicleDetail.documents.types.insurance', hasExpiry: true, category: 'vehicle-insurance', expiryField: 'insurance_expiry' },
  { type: 'FITNESS_CERTIFICATE', labelKey: 'fleet.vehicleDetail.documents.types.fitness', hasExpiry: true, category: 'vehicle-fitness', expiryField: 'fitness_expiry' },
  { type: 'PUC_CERTIFICATE', labelKey: 'fleet.vehicleDetail.documents.types.puc', hasExpiry: true, category: 'vehicle-puc', expiryField: 'pollution_expiry' },
  { type: 'PERMIT', labelKey: 'fleet.vehicleDetail.documents.types.permit', hasExpiry: true, category: 'vehicle-permit', expiryField: 'permit_expiry' },
] as const;
