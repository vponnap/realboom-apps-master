import {
  AUDIT_ADDITIONAL_CARD_TITLE_KEY,
  AUDIT_DETAIL_CARDS,
  AUDIT_DETAIL_LABEL_KEYS,
  AUDIT_IDENTIFIERS_CARD,
  AUDIT_OUTCOME_BADGE,
  AUDIT_OUTCOME_LABEL_KEYS,
  AUDIT_STATUS_BADGE,
  AUDIT_SYSTEM_USER_TYPES,
  AUDIT_USER_TYPE_LABEL_KEYS,
  AuditDetailCardDef,
  AuditDetailFieldDef,
} from './audit-events.constants';
import { auditHumanize } from './audit-events.format';
import { AuditDetailCard, AuditDetailNote, AuditDetailRow, AuditEvent } from './audit-events.models';

const YES_KEY = 'adminAuditEvents.detail.yes';
const NO_KEY = 'adminAuditEvents.detail.no';
const NEUTRAL_CHIP = 'wk-chip--neutral';

/** Label of a `details` key: the translation key when known, otherwise the humanised key (never UPPERCASE run-together). */
export function auditDetailLabel(key: string): { labelKey: string | null; label: string } {
  return Object.prototype.hasOwnProperty.call(AUDIT_DETAIL_LABEL_KEYS, key)
    ? { labelKey: AUDIT_DETAIL_LABEL_KEYS[key], label: '' }
    : { labelKey: null, label: auditHumanize(key) };
}

function rawValue(event: AuditEvent, def: AuditDetailFieldDef): string {
  const bag = (def.source === 'details' ? (event.details ?? {}) : event) as unknown as Record<string, unknown>;
  const v = bag[def.key];
  if (v === null || v === undefined || v === '') return '';
  return Array.isArray(v) ? v.join(', ') : String(v);
}

/** User type shown to people: events of the platform itself (service/anonymous, no user id) read as System. */
function userTypeValue(event: AuditEvent): string {
  const type = (event.userType ?? '').toUpperCase();
  if (!event.userId && (!type || AUDIT_SYSTEM_USER_TYPES.includes(type))) return 'SYSTEM';
  return type;
}

function buildRow(event: AuditEvent, def: AuditDetailFieldDef): AuditDetailRow | null {
  let value = def.type === 'userType' ? userTypeValue(event) : rawValue(event, def);
  if (!value) return null;
  const label =
    def.source === 'details'
      ? auditDetailLabel(def.key)
      : { labelKey: `adminAuditEvents.drawer.fields.${def.key}`, label: '' };
  let valueKey: string | null = null;
  let chipClass = '';
  switch (def.type) {
    case 'outcome':
      valueKey = AUDIT_OUTCOME_LABEL_KEYS[value] ?? null;
      chipClass = AUDIT_OUTCOME_BADGE[value] ?? NEUTRAL_CHIP;
      break;
    case 'status':
      chipClass = AUDIT_STATUS_BADGE[value.toUpperCase()] ?? NEUTRAL_CHIP;
      break;
    case 'userType':
      valueKey = AUDIT_USER_TYPE_LABEL_KEYS[value] ?? null;
      if (!valueKey) value = auditHumanize(value);
      break;
    case 'bool':
      valueKey = value.toLowerCase() === 'true' ? YES_KEY : NO_KEY;
      break;
    default:
      break;
  }
  return { ...label, value, valueKey, type: def.type, chipClass, action: def.action ?? null };
}

function isFailed(event: AuditEvent): boolean {
  return !!event.outcome && event.outcome !== 'SUCCESS';
}

function buildCard(event: AuditEvent, def: AuditDetailCardDef, used: Set<string>): AuditDetailCard | null {
  if (def.requiresAny && !def.requiresAny.some((k) => hasValue((event as unknown as Record<string, unknown>)[k]))) return null;
  const highlight = isFailed(event) && !!def.failureKeys?.length;
  const rows: AuditDetailRow[] = [];
  const noteItems: AuditDetailRow[] = [];
  for (const field of def.fields) {
    if (field.source === 'details') used.add(field.key);
    const row = buildRow(event, field);
    if (!row) continue;
    if (highlight && field.source === 'details' && def.failureKeys?.includes(field.key)) noteItems.push(row);
    else rows.push(row);
  }
  const note: AuditDetailNote | null =
    noteItems.length && def.failureHeadingKey ? { headingKey: def.failureHeadingKey, items: noteItems } : null;
  if (!rows.length && !note) return null;
  return { id: def.id, titleKey: def.titleKey, icon: def.icon, rows, note };
}

function hasValue(v: unknown): boolean {
  return !(v === null || v === undefined || v === '' || (Array.isArray(v) && v.length === 0));
}

/**
 * Detail cards of one event, grouped by event type (request + caller for access, delivery for communication,
 * gateway call for payments), then identifiers and timing, then any `details` keys no card showed (humanised).
 */
export function buildAuditDetailCards(event: AuditEvent): AuditDetailCard[] {
  const used = new Set<string>();
  const defs = AUDIT_DETAIL_CARDS[event.eventType] ?? AUDIT_DETAIL_CARDS['DOMAIN'];
  const cards: AuditDetailCard[] = [];
  for (const def of [...defs, AUDIT_IDENTIFIERS_CARD]) {
    const card = buildCard(event, def, used);
    if (card) cards.push(card);
  }
  const extra: AuditDetailRow[] = Object.entries(event.details ?? {})
    .filter(([key, value]) => !used.has(key) && hasValue(value))
    .map(([key, value]) => ({
      ...auditDetailLabel(key),
      value: String(value),
      valueKey: null,
      type: 'text' as const,
      chipClass: '',
      action: null,
    }));
  if (extra.length) {
    cards.push({ id: 'additional', titleKey: AUDIT_ADDITIONAL_CARD_TITLE_KEY, icon: 'bi-list-columns-reverse', rows: extra, note: null });
  }
  return cards;
}
