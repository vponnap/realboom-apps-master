/** Per-deployment branding, loaded at runtime from the JSON file named by environment.configFile. */
export interface BrandingConfig {
  appName: string;
  tagline: string;
  poweredBy: string;
  logoImagePath: string;
  favicon: string;
}
