import { Component, Input } from '@angular/core';
import { RouOption } from 'rou-shared-lib';
import {
  DEFAULT_EVENT_TYPE_LEVELS, EVENT_TYPE_LABEL_KEYS, EVENT_TYPE_LEVEL, MAX_PLAN_NAME, VERTICAL_SUGGESTIONS, PLACE_TYPES, PLACE_TYPE_LABEL_KEYS,
  SCOPE_LEVELS, SCOPE_LEVEL_LABEL_KEYS,
} from '../franchise-admin.constants';
import { PeriodGroup, ScopeGroup } from '../franchise-admin.forms';
import { eventTypeOptionsFor, labelKey } from '../franchise-admin.helpers';
import { EventTypeEntry, ScopeLevel } from '../franchise-admin.models';

/** The "applies to" part of a rule form (scope level and the parts it needs) and its effective days. */
@Component({
  selector: 'app-franchise-scope-fields',
  standalone: false,
  templateUrl: './franchise-scope-fields.html',
  styleUrl: './franchise-component.scss',
})
export class FranchiseScopeFields {
  readonly verticals = VERTICAL_SUGGESTIONS;
  @Input({ required: true }) scope!: ScopeGroup;
  @Input({ required: true }) period!: PeriodGroup;

  /** The scope levels the screen offers; commission plans add the place-type level. */
  @Input() levels: readonly ScopeLevel[] = SCOPE_LEVELS;
  /**
   * The levels whose rule may name an event type. Commission plans pass every level that names a vertical (the event type is then
   * optional, required only on EVENT_TYPE_VERTICAL); the other rules keep the default (only the event-type level, which they never offer).
   */
  @Input() eventTypeLevels: readonly ScopeLevel[] = DEFAULT_EVENT_TYPE_LEVELS;
  readonly levelKeys = SCOPE_LEVEL_LABEL_KEYS;
  readonly placeTypes = PLACE_TYPES;
  readonly placeTypeKeys = PLACE_TYPE_LABEL_KEYS;
  readonly maxPlanName = MAX_PLAN_NAME;
  /** The existing named plans of the chosen application (PLAN level); the screen reads them. */
  @Input() planItems: readonly RouOption[] = [];
  @Input() planLoading = false;
  /** The organization's event type catalog (commission plans only); the screen reads it. */
  @Input() eventTypes: readonly EventTypeEntry[] = [];

  get level(): string {
    return this.scope.controls.scopeLevel.value;
  }

  get showFranchise(): boolean {
    return this.level === 'FRANCHISE';
  }

  get showCity(): boolean {
    return this.level === 'CITY_VERTICAL';
  }

  /** The place type (and optionally a country) of a PLACE_TYPE_VERTICAL scope. */
  get showPlaceType(): boolean {
    return this.level === 'PLACE_TYPE_VERTICAL';
  }

  /** The event type: on EVENT_TYPE_VERTICAL, and on the other levels the screen allows it for. */
  get showEventType(): boolean {
    return this.eventTypeLevels.includes(this.level as ScopeLevel);
  }

  /** Only the event-type level needs one; elsewhere a blank event type means the plan is for every event. */
  get eventTypeRequired(): boolean {
    return this.level === EVENT_TYPE_LEVEL;
  }

  /**
   * The event types a plan may name, from the organization's event type catalog (read by the screen; never a fixed list here). Empty
   * when the catalog could not be read (for example without EVENT_TYPE_LIST): a code is then typed, and the server still checks it.
   */
  get eventTypeOptions(): readonly string[] {
    return eventTypeOptionsFor(this.eventTypes, this.scope.controls.vertical.value);
  }

  /** The translation key of an event type code, or the code itself when the catalog code has no label (shown as it is). */
  eventTypeLabel(code: string): string {
    return labelKey(EVENT_TYPE_LABEL_KEYS, code) ?? code;
  }

  /** A named plan (PLAN): an existing plan picked by its code, or a new plan named here. */
  get showPlan(): boolean {
    return this.level === 'PLAN';
  }

  /** True when an existing plan is picked: the name field then renames it (blank keeps its name) instead of naming a new plan. */
  get planPicked(): boolean {
    return !!this.scope.controls.planCode.value.trim();
  }

  /** A franchise scope may name a vertical too; CITY_VERTICAL, PLACE_TYPE_VERTICAL, EVENT_TYPE_VERTICAL, VERTICAL and PLAN need one. */
  get showVertical(): boolean {
    return this.level === 'FRANCHISE' || this.level === 'PLAN' || this.level === 'CITY_VERTICAL' || this.level === 'PLACE_TYPE_VERTICAL' || this.level === 'EVENT_TYPE_VERTICAL' || this.level === 'VERTICAL';
  }
}
