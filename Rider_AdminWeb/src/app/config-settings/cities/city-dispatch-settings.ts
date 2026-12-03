import { Component, DestroyRef, Input, OnChanges, SimpleChanges, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, Validators } from '@angular/forms';
import { TranslateService } from '@ngx-translate/core';
import { RouPrivilegeAccessService } from 'rou-shared-lib';
import { finalize } from 'rxjs/operators';
import { VEHICLE_TYPES } from '../../fare-engine/fare-engine.constants';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { NotificationService } from '../../shared/services/notification-service';
import { StatusTone, statusTone } from '../../shared/ui/ui.constants';
import {
  CITY_SETTING_GROUPS,
  CITY_SETTING_GROUP_LABEL_KEYS,
  RADIUS_STEPS_MAX_COUNT,
  SETTING_ENUM_VALUE_LABEL_KEYS,
  SETTING_KEY_MAX_PICKUP_KM,
  SETTING_SOURCE_LABEL_KEYS,
  SETTING_SOURCE_TONES,
  TIER_RADIUS_SUGGESTIONS,
} from '../city-settings.constants';
import {
  formatSteps,
  formatVehicleSteps,
  numericSetting,
  parseStepsJson,
  parseStepsText,
  parseVehicleStepsJson,
  settingLabelKey,
  stepsError,
  vehicleRowsError,
  vehicleRowsToPayload,
} from '../city-settings.helpers';
import { CitySettingGroup, CitySettingRow, MessageRef, VehicleStepsRow } from '../city-settings.models';
import { REASON_MAX, RISK_LABEL_KEYS } from '../settings/config-settings.constants';
import { ChangeOutcome, SettingPayloadValue } from '../settings/config-settings.models';
import { ConfigSettingsService } from '../settings/config-settings.service';
import { formatValue, humanizeKey } from '../settings/setting-value.formatter';
import { toFormText, toPayloadValue, valueValidators } from '../settings/setting-validators';
import { CityView } from './cities.models';
import { CityDispatchSettingsService } from './city-dispatch.service';

/**
 * "Dispatch & radius" tab of a city: the city's overrides of the radius, dispatch, area and fee settings, each with
 * its effective value and where it comes from (City / Global / Default), an editor, and "use global" (removes the
 * override). Writes go through the Config settings API, so HIGH-risk changes follow its maker-checker flow.
 */
@Component({
  selector: 'app-city-dispatch-settings',
  standalone: false,
  templateUrl: './city-dispatch-settings.html',
  styleUrl: './city-dispatch-settings.scss',
})
export class CityDispatchSettings implements OnChanges {
  private readonly service = inject(CityDispatchSettingsService);
  private readonly settings = inject(ConfigSettingsService);
  private readonly errors = inject(ApiErrorService);
  private readonly notifier = inject(NotificationService);
  private readonly translate = inject(TranslateService);
  private readonly access = inject(RouPrivilegeAccessService);
  private readonly destroyRef = inject(DestroyRef);

  @Input({ required: true }) city!: CityView;

  readonly groups = CITY_SETTING_GROUPS;
  readonly groupLabelKeys = CITY_SETTING_GROUP_LABEL_KEYS;
  readonly vehicleTypes = VEHICLE_TYPES;
  readonly reasonMax = REASON_MAX;
  readonly maxSteps = RADIUS_STEPS_MAX_COUNT;

  readonly rows = signal<CitySettingRow[]>([]);
  readonly loading = signal(false);
  readonly loadError = signal('');
  /** Key of the setting being edited, or null. */
  readonly editingKey = signal<string | null>(null);
  readonly saving = signal(false);
  readonly formError = signal('');
  /** Change request opened by the last HIGH-risk change (202), shown as a banner. */
  readonly pendingRequestId = signal<string | null>(null);
  /** Row waiting for the "use global" confirmation. */
  readonly resetRow = signal<CitySettingRow | null>(null);

  /** Radius steps being edited, one text per step. */
  stepsDraft: string[] = [];
  /** Per-vehicle-type rows being edited. */
  vehicleDraft: VehicleStepsRow[] = [];
  readonly valueControl = new FormControl('', { nonNullable: true });
  readonly reasonControl = new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.maxLength(REASON_MAX)] });
  readonly resetReason = new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.maxLength(REASON_MAX)] });

  /** Rows by section, in the catalogue order. */
  readonly rowsByGroup = computed(() => {
    const byGroup = new Map<CitySettingGroup, CitySettingRow[]>();
    for (const row of this.rows()) byGroup.set(row.def.group, [...(byGroup.get(row.def.group) ?? []), row]);
    return byGroup;
  });

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['city'] && this.city) {
      this.cancelEdit();
      this.resetRow.set(null);
      this.load();
    }
  }

  load(): void {
    this.loading.set(true);
    this.loadError.set('');
    this.service
      .load(this.city.code)
      .pipe(finalize(() => this.loading.set(false)), takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (rows) => this.rows.set(rows),
        error: (e: unknown) => this.loadError.set(this.errors.messageFor(e, 'adminConfigCities.dispatch.loadError')),
      });
  }

  rowsOf(group: CitySettingGroup): CitySettingRow[] {
    return this.rowsByGroup().get(group) ?? [];
  }

  /** Whether the user may change values (CONFIG_SETTING_UPDATE). */
  get canUpdate(): boolean {
    return this.access.can('CONFIG_SETTING_UPDATE');
  }

  /** A row can be edited when the catalogue has it and allows city overrides. */
  editable(row: CitySettingRow): boolean {
    return !!row.definition && row.definition.cityOverridable && row.definition.active !== false;
  }

  // ---- display -------------------------------------------------------------------------------

  label(row: CitySettingRow): string {
    const key = settingLabelKey(row.def.key);
    return key ? this.translate.instant(key) : humanizeKey(row.def.key);
  }

  /** Display text of the effective value: steps as "2 → 4 → 6", flags as Enabled/Disabled, enum codes through their labels. */
  valueText(row: CitySettingRow, raw: string | null = row.effective): string {
    const none = this.translate.instant('adminShared.fields.none');
    if (raw === null || raw === undefined || raw === '') return none;
    if (row.def.editor === 'steps') {
      const steps = parseStepsJson(raw);
      return steps.length ? `${formatSteps(steps)} km` : raw;
    }
    if (row.def.editor === 'vehicleSteps') {
      return formatVehicleSteps(raw) ?? this.translate.instant('adminConfigCities.dispatch.noVehicleSteps');
    }
    const enumKey = SETTING_ENUM_VALUE_LABEL_KEYS[row.def.key]?.[raw];
    if (enumKey) return this.translate.instant(enumKey);
    if (!row.definition) return raw;
    const v = formatValue(row.definition, raw);
    if (v.textKey) return this.translate.instant(v.textKey);
    return v.unit ? `${v.text} ${v.unit}` : v.text;
  }

  sourceLabel(row: CitySettingRow): string {
    const key = SETTING_SOURCE_LABEL_KEYS[row.source];
    return key ? this.translate.instant(key) : row.source;
  }

  sourceTone(row: CitySettingRow): StatusTone {
    return statusTone(SETTING_SOURCE_TONES, row.source);
  }

  riskLabel(risk: string): string {
    const key = RISK_LABEL_KEYS[risk];
    return key ? this.translate.instant(key) : risk;
  }

  enumOptions(row: CitySettingRow): { value: string; label: string }[] {
    return (row.definition?.enumValues ?? []).map((value) => {
      const key = SETTING_ENUM_VALUE_LABEL_KEYS[row.def.key]?.[value];
      return { value, label: key ? this.translate.instant(key) : value };
    });
  }

  /** Steps suggested for the city's tier, or null when it has no tier. */
  get tierSuggestion(): { steps: readonly number[]; maxPickupKm: number } | null {
    return (this.city?.tier && TIER_RADIUS_SUGGESTIONS[this.city.tier]) || null;
  }

  // ---- edit ----------------------------------------------------------------------------------

  startEdit(row: CitySettingRow): void {
    if (!this.canUpdate || !this.editable(row) || !row.definition) return;
    this.resetRow.set(null);
    this.editingKey.set(row.def.key);
    this.formError.set('');
    this.reasonControl.reset('');
    if (row.def.editor === 'steps') {
      this.stepsDraft = parseStepsJson(row.effective).map(String);
      if (!this.stepsDraft.length) this.stepsDraft = [''];
    } else if (row.def.editor === 'vehicleSteps') {
      this.vehicleDraft = parseVehicleStepsJson(row.effective);
    } else {
      this.valueControl.setValidators(valueValidators(row.definition));
      this.valueControl.reset(toFormText(row.definition, row.effective));
    }
  }

  cancelEdit(): void {
    this.editingKey.set(null);
    this.formError.set('');
    this.stepsDraft = [];
    this.vehicleDraft = [];
  }

  isEditing(row: CitySettingRow): boolean {
    return this.editingKey() === row.def.key;
  }

  addStep(): void {
    if (this.stepsDraft.length < RADIUS_STEPS_MAX_COUNT) this.stepsDraft = [...this.stepsDraft, ''];
  }

  removeStep(index: number): void {
    this.stepsDraft = this.stepsDraft.filter((_, i) => i !== index);
  }

  setStep(index: number, value: string): void {
    this.stepsDraft = this.stepsDraft.map((s, i) => (i === index ? value : s));
  }

  /** Fills the steps editor with the city tier's suggestion (nothing is saved). */
  applyTierSuggestion(): void {
    const suggestion = this.tierSuggestion;
    if (suggestion) this.stepsDraft = suggestion.steps.map(String);
  }

  addVehicleRow(): void {
    this.vehicleDraft = [...this.vehicleDraft, { vehicleType: '', steps: '' }];
  }

  removeVehicleRow(index: number): void {
    this.vehicleDraft = this.vehicleDraft.filter((_, i) => i !== index);
  }

  setVehicleRow(index: number, field: keyof VehicleStepsRow, value: string): void {
    this.vehicleDraft = this.vehicleDraft.map((r, i) => (i === index ? { ...r, [field]: value } : r));
  }

  /** Maximum pickup distance in force for this city (caps every radius step), or null. */
  get maxPickupKm(): number | null {
    return numericSetting(this.rows(), SETTING_KEY_MAX_PICKUP_KM);
  }

  /** Problem of the value being edited, or null when it can be saved. */
  draftError(row: CitySettingRow): MessageRef | null {
    if (row.def.editor === 'steps') {
      const steps = parseStepsText(this.stepsDraft.join(','));
      if (steps === null || steps.length !== this.stepsDraft.filter((s) => s.trim()).length || this.stepsDraft.some((s) => !s.trim())) {
        return { key: 'adminConfigCities.dispatch.errors.stepsNumber', params: {} };
      }
      return stepsError(steps, this.maxPickupKm);
    }
    if (row.def.editor === 'vehicleSteps') return vehicleRowsError(this.vehicleDraft, this.maxPickupKm);
    const errors = this.valueControl.errors;
    if (!errors) return null;
    if (errors['required']) return { key: 'adminConfigSettings.edit.errors.required', params: {} };
    if (errors['range']) {
      const e = errors['range'] as { min: number | null; max: number | null };
      return { key: 'adminConfigSettings.constraint.range', params: { min: e.min ?? '−∞', max: e.max ?? '∞', unit: row.definition?.unit ?? '' } };
    }
    if (errors['integer']) return { key: 'adminConfigSettings.edit.errors.integer', params: {} };
    if (errors['number']) return { key: 'adminConfigSettings.edit.errors.number', params: {} };
    return { key: 'adminConfigSettings.edit.errors.enum', params: {} };
  }

  /** The value to send for the row being edited. Call only when {@link draftError} is null. */
  private payloadOf(row: CitySettingRow): SettingPayloadValue {
    if (row.def.editor === 'steps') return parseStepsText(this.stepsDraft.join(',')) ?? [];
    if (row.def.editor === 'vehicleSteps') return vehicleRowsToPayload(this.vehicleDraft);
    return toPayloadValue(row.definition!, this.valueControl.value);
  }

  save(row: CitySettingRow): void {
    this.reasonControl.markAsTouched();
    this.valueControl.markAsTouched();
    if (this.saving() || this.draftError(row) || this.reasonControl.invalid || !this.reasonControl.value.trim()) return;
    this.saving.set(true);
    this.formError.set('');
    this.service
      .save(row.def.key, this.city.code, this.payloadOf(row), this.reasonControl.value)
      .pipe(finalize(() => this.saving.set(false)), takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (outcome) => {
          this.cancelEdit();
          this.afterChange(outcome);
        },
        error: (e: unknown) => this.formError.set(this.writeError(e)),
      });
  }

  // ---- use global ----------------------------------------------------------------------------

  askUseGlobal(row: CitySettingRow): void {
    if (row.source !== 'CITY') return;
    this.cancelEdit();
    this.resetReason.reset('');
    this.resetRow.set(row);
  }

  cancelUseGlobal(): void {
    this.resetRow.set(null);
  }

  confirmUseGlobal(): void {
    const row = this.resetRow();
    this.resetReason.markAsTouched();
    if (!row || this.resetReason.invalid || !this.resetReason.value.trim()) return;
    this.resetRow.set(null);
    this.service
      .useGlobal(row.def.key, this.city.code, this.resetReason.value)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (outcome) => this.afterChange(outcome),
        error: (e: unknown) => this.notifier.error(this.writeError(e)),
      });
  }

  /** Applied/scheduled → success toast; 202 → info toast and the pending banner. Reloads the rows either way. */
  private afterChange(outcome: ChangeOutcome): void {
    const msg = this.settings.describeOutcome(outcome);
    const text = this.translate.instant(msg.key, msg.params);
    if (outcome.status === 'PENDING_APPROVAL') {
      this.pendingRequestId.set(outcome.changeRequestId);
      this.notifier.info(text);
    } else {
      this.notifier.success(text);
    }
    this.load();
  }

  private writeError(e: unknown): string {
    if (this.errors.toError(e).status === 409) return this.translate.instant('adminConfigSettings.edit.conflict');
    return this.errors.messageFor(e, 'adminConfigCities.dispatch.saveError');
  }
}
