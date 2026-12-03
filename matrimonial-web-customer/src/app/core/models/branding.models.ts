/** Per-deployment branding, loaded at runtime from the JSON file named by environment.configFile. */
export interface BrandingConfig {
  appName: string;
  tagline: string;
  poweredBy: string;
  logoImagePath: string;
  favicon: string;
  /** Contact details shown on the Help screen; a blank value hides that line. */
  supportEmail?: string;
  supportPhone?: string;
  supportWhatsapp?: string;
  /** The company named in the Terms and the Privacy Policy, with its address and the grievance officer's contact. */
  legalName?: string;
  legalAddress?: string;
  grievanceOfficer?: string;
  grievanceEmail?: string;
}
