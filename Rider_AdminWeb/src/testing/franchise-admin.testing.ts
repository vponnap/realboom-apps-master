import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA, Provider, Type, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ReactiveFormsModule, FormsModule } from '@angular/forms';
import { provideRouter } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { vi } from 'vitest';
import { PrivilegeStub } from './component-test.helpers';
import { NotificationService } from '../app/shared/services/notification-service';
import { FranchiseClosePanel } from '../app/franchise-admin/components/franchise-close-panel';
import { FranchiseCodePipe } from '../app/franchise-admin/components/franchise-code.pipe';
import { FranchiseDirectoryState, FranchiseOption } from '../app/franchise-admin/components/franchise-directory.models';
import { FranchiseDirectory } from '../app/franchise-admin/components/franchise-directory.service';
import { FranchisePicker } from '../app/franchise-admin/components/franchise-picker';
import { FranchiseFeeTerms } from '../app/franchise-admin/components/franchise-fee-terms';
import { FranchiseFormHeader } from '../app/franchise-admin/components/franchise-form-header';
import { FranchiseMoneyPipe } from '../app/franchise-admin/components/franchise-money.pipe';
import { FranchiseScopeFields } from '../app/franchise-admin/components/franchise-scope-fields';
import { FranchiseScopeFilter } from '../app/franchise-admin/components/franchise-scope-filter';
import { FranchiseAdminService } from '../app/franchise-admin/franchise-admin.service';
import { FeeScheduleRow, PageResult, RuleScope } from '../app/franchise-admin/franchise-admin.models';

/** Test helpers of the franchise screens (not part of the app). */

export function pageOf<T>(items: T[], totalElements = items.length): PageResult<T> {
  return { items, page: 0, size: 20, totalElements };
}

export function scope(level: RuleScope['level'] = 'PLATFORM', over: Partial<RuleScope> = {}): RuleScope {
  return { level, franchiseId: '', cityCode: '', vertical: '', ...over };
}

export const feeRow = (over: Partial<FeeScheduleRow> = {}): FeeScheduleRow => ({
  id: 'fee-1',
  scope: scope('VERTICAL', { vertical: 'RIDE' }),
  terms: { feeType: 'FIXED', fixedAmount: { code: 'INR', value: 100000 }, percentageBp: null, percentageBase: null, minAmount: null, maxAmount: null, gstTreatment: 'INCLUSIVE', gstRateBp: 1800 },
  maxAgents: 20,
  maxMembers: null,
  scheduleVersion: 1,
  effectiveFrom: '2026-01-01',
  effectiveTo: null,
  version: 0,
  ...over,
});

/**
 * An in-memory stand-in for the franchise directory: the franchises given are "read" at once, codes and labels come from them, and
 * an id it does not know shows as itself, as the real one does. {@code state} can be set to test a list that could not be read.
 */
export function franchiseDirectoryStub(franchises: FranchiseOption[] = [], state: FranchiseDirectoryState = 'ready') {
  const all = signal<readonly FranchiseOption[]>(franchises);
  const stateSignal = signal<FranchiseDirectoryState>(state);
  return {
    all: all.asReadonly(),
    state: stateSignal,
    load: vi.fn(),
    codeOf: (id: string | null | undefined): string => (id ? all().find((f) => f.unitId === id)?.code ?? id : ''),
    labelOf: (id: string | null | undefined): string => (id ? all().find((f) => f.unitId === id)?.label ?? id : ''),
  };
}

/** Configures a screen of the franchise module with real child components, a stubbed service and the given privileges. */
export async function configureScreen(
  screen: Type<unknown>,
  service: Partial<Record<keyof FranchiseAdminService, unknown>>,
  privileges: string[],
  notifier: { success: unknown; error: unknown },
  extra: Provider[] = [],
): Promise<PrivilegeStub> {
  const access = new PrivilegeStub(privileges);
  await TestBed.configureTestingModule({
    declarations: [...new Set<Type<unknown>>([screen, FranchiseScopeFilter, FranchiseScopeFields, FranchiseFeeTerms, FranchiseClosePanel, FranchiseMoneyPipe,
      FranchisePicker, FranchiseCodePipe, FranchiseFormHeader])],
    imports: [CommonModule, FormsModule, ReactiveFormsModule, TranslateModule.forRoot(), RouSharedLibModule],
    schemas: [NO_ERRORS_SCHEMA],
    providers: [
      provideRouter([]),
      { provide: FranchiseAdminService, useValue: service },
      { provide: FranchiseDirectory, useValue: franchiseDirectoryStub() },
      { provide: NotificationService, useValue: notifier },
      { provide: RouPrivilegeAccessService, useValue: access },
      ...extra,
    ],
  }).compileComponents();
  return access;
}

/** The text of every element matching the selector. */
export function texts(root: HTMLElement, selector: string): string[] {
  return Array.from(root.querySelectorAll(selector)).map((e) => (e.textContent ?? '').trim());
}

/** Buttons of the root whose visible text contains {@code label}. */
export function buttonsLabelled(root: HTMLElement, label: string): HTMLButtonElement[] {
  return Array.from(root.querySelectorAll('button')).filter((b) => (b.textContent ?? '').includes(label));
}
