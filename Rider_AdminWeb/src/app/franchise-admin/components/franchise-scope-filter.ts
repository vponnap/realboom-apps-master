import { Component, EventEmitter, Input, Output } from '@angular/core';
import { FormControl, FormGroup } from '@angular/forms';
import { VERTICAL_SUGGESTIONS, SCOPE_LEVELS, SCOPE_LEVEL_LABEL_KEYS } from '../franchise-admin.constants';
import { ScopeLevel } from '../franchise-admin.models';

/** The filter controls of a rule list. */
export type RuleFilterGroup = FormGroup<{
  scopeLevel: FormControl<ScopeLevel | ''>;
  franchiseId: FormControl<string>;
  cityCode: FormControl<string>;
  vertical: FormControl<string>;
  activeOn: FormControl<string>;
}>;

/** Filter bar shared by the four rule lists: scope level, franchise, city, vertical and the day a rule must be in force. */
@Component({
  selector: 'app-franchise-scope-filter',
  standalone: false,
  templateUrl: './franchise-scope-filter.html',
  styleUrl: './franchise-component.scss',
})
export class FranchiseScopeFilter {
  readonly verticals = VERTICAL_SUGGESTIONS;
  @Input({ required: true }) group!: RuleFilterGroup;
  @Input() busy = false;
  @Output() applied = new EventEmitter<void>();
  @Output() cleared = new EventEmitter<void>();

  /** The scope levels the list can be filtered by. */
  @Input() levels: readonly ScopeLevel[] = SCOPE_LEVELS;
  readonly levelKeys = SCOPE_LEVEL_LABEL_KEYS;
}
