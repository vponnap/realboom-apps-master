import { PendingChange, SettingDefinition, SettingValue } from './settings/config-settings.models';

/** Where an effective value comes from (Rider_ConfigService SettingResolver). */
export type SettingSource = 'CITY' | 'GLOBAL' | 'DEFAULT';

/** How the Dispatch & radius tab edits a setting. */
export type CitySettingEditor = 'steps' | 'vehicleSteps' | 'value';

/** The section a per-city setting is listed under. */
export type CitySettingGroup = 'dispatch' | 'location' | 'ride' | 'pricing';

/** A setting the city screens know by name. */
export interface CitySettingDef {
  key: string;
  group: CitySettingGroup;
  editor: CitySettingEditor;
}

/** One row of the Dispatch & radius tab: the city's own value, the effective one and where it comes from. */
export interface CitySettingRow {
  def: CitySettingDef;
  /** Null when the catalogue does not have this key (yet). */
  definition: SettingDefinition | null;
  cityValue: SettingValue | null;
  effective: string | null;
  source: SettingSource;
  pending: PendingChange | null;
}

/** One line of the per-vehicle-type radius editor; `steps` is the text the user typed ("2, 4, 6"). */
export interface VehicleStepsRow {
  vehicleType: string;
  steps: string;
}

/** A validation message as a translation key and its parameters. */
export interface MessageRef {
  key: string;
  params: Record<string, string | number>;
}
