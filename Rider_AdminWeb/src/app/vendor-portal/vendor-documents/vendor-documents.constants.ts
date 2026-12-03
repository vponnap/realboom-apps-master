/** Config for the vendor documents upload page. Labels are `adminVendorPortal.documents.docs.*` keys. */

export interface DocRequirement {
  id: string;
  labelKey: string;
}

export const DOC_REQUIREMENTS: ReadonlyArray<DocRequirement> = [
  { id: 'gst_cert', labelKey: 'adminVendorPortal.documents.docs.gstCert' },
  { id: 'pan_card', labelKey: 'adminVendorPortal.documents.docs.panCard' },
  { id: 'trade_licence', labelKey: 'adminVendorPortal.documents.docs.tradeLicence' },
  { id: 'cancelled_cheque', labelKey: 'adminVendorPortal.documents.docs.cancelledCheque' },
  { id: 'fleet_agreement', labelKey: 'adminVendorPortal.documents.docs.fleetAgreement' },
];
