import { JSON_PREVIEW_MAX } from './config-settings.constants';
import { ConstraintHint, FormattedValue, SettingDefinition } from './config-settings.models';

const HOUR = 3600;
const MINUTE = 60;

/** "1h 30m" style text of a duration in seconds; plain seconds below one minute. */
export function formatDuration(seconds: number): string {
  if (!Number.isFinite(seconds) || seconds < 0) return String(seconds);
  if (seconds < MINUTE) return `${seconds}s`;
  const h = Math.floor(seconds / HOUR);
  const m = Math.floor((seconds % HOUR) / MINUTE);
  const s = seconds % MINUTE;
  return [h ? `${h}h` : '', m ? `${m}m` : '', s ? `${s}s` : ''].filter(Boolean).join(' ');
}

/** Typed display of a stored value; `textKey` is set for booleans (translated by the caller). */
export function formatValue(def: SettingDefinition, raw: string | null | undefined): FormattedValue {
  if (raw === null || raw === undefined || raw === '') return { textKey: null, text: '', unit: null };
  const unit = def.unit ?? null;
  switch (def.valueType) {
    case 'BOOLEAN':
      return {
        textKey: raw.trim().toLowerCase() === 'true' ? 'adminConfigSettings.value.enabled' : 'adminConfigSettings.value.disabled',
        text: raw,
        unit: null,
      };
    case 'DURATION_SECONDS': {
      const n = Number(raw);
      const long = Number.isFinite(n) && n >= MINUTE ? ` (${formatDuration(n)})` : '';
      return { textKey: null, text: `${raw}${long}`, unit: unit ?? 's' };
    }
    case 'JSON': {
      const one = raw.replace(/\s+/g, ' ');
      return { textKey: null, text: one.length > JSON_PREVIEW_MAX ? `${one.slice(0, JSON_PREVIEW_MAX)}…` : one, unit };
    }
    default:
      return { textKey: null, text: raw, unit };
  }
}

/** "Allowed 1 to 20 drivers"-style constraint as translation key + params; null when unconstrained. */
export function constraintOf(def: SettingDefinition): ConstraintHint | null {
  const unit = def.unit ?? '';
  switch (def.valueType) {
    case 'ENUM':
      return def.enumValues?.length ? { key: 'adminConfigSettings.constraint.oneOf', params: { values: def.enumValues.join(', ') } } : null;
    case 'STRING':
      return def.min || def.max
        ? { key: 'adminConfigSettings.constraint.length', params: { min: def.min ?? '0', max: def.max ?? '∞' } }
        : null;
    case 'BOOLEAN':
    case 'JSON':
      return null;
    default:
      return def.min || def.max
        ? { key: 'adminConfigSettings.constraint.range', params: { min: def.min ?? '−∞', max: def.max ?? '∞', unit } }
        : null;
  }
}

/**
 * Readable title of a setting derived from the last segment of its dotted key:
 * "dispatch.acceptanceRateInfluenceKm" -> "Acceptance rate influence km". The catalog has no display name field.
 */
export function humanizeKey(key: string): string {
  const last = key.split('.').pop() ?? key;
  const words = last
    .replace(/[_-]+/g, ' ')
    .replace(/([a-z0-9])([A-Z])/g, '$1 $2')
    .replace(/([A-Z]+)([A-Z][a-z])/g, '$1 $2')
    .trim()
    .toLowerCase();
  return words ? words.charAt(0).toUpperCase() + words.slice(1) : key;
}
