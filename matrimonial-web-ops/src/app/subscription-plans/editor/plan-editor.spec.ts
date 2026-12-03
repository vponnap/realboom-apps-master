import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { RouSharedLibModule } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { SubscriptionPlan } from '../../shared/models/models';
import { ApiService } from '../../shared/services/api-service';
import { ToastService } from '../../shared/services/toast-service';
import { PLAN_TEMPLATES } from '../subscription-plans.constants';
import { PLAN_EDITOR_DUPLICATE_PARAM, PLAN_EDITOR_TEMPLATE_PARAM, PlanEditor } from './plan-editor';

const PLAN = (extra: Partial<SubscriptionPlan> = {}) =>
  ({
    id: 'p1',
    name: 'Gold',
    durationDays: 180,
    price: { code: 'INR', value: 1500 },
    active: false,
    tier: 'GOLD',
    tagline: 'Best',
    benefits: ['Line one', 'Line two'],
    contactViews: 30,
    unlimitedInterests: true,
    premiumSearchFilters: true,
    profileHighlight: false,
    relationshipManager: true,
    recommended: true,
    sortOrder: 2,
    listPrice: { code: 'INR', value: 2000 },
    discountPercent: 25,
    ...extra,
  }) as SubscriptionPlan;
const NS = 'matrimonyOps.subscriptionPlans.';

describe('PlanEditor', () => {
  let api: { get: ReturnType<typeof vi.fn>; post: ReturnType<typeof vi.fn>; put: ReturnType<typeof vi.fn> };
  let toast: { success: ReturnType<typeof vi.fn> };
  let router: { navigate: ReturnType<typeof vi.fn> };
  const parent = {};

  function create(opts: { id?: string; query?: Record<string, string>; noParent?: boolean } = {}): PlanEditor {
    TestBed.configureTestingModule({
      declarations: [PlanEditor],
      imports: [TranslateModule.forRoot(), ReactiveFormsModule, RouSharedLibModule],
      providers: [
        { provide: ApiService, useValue: api },
        { provide: ToastService, useValue: toast },
        { provide: Router, useValue: router },
        {
          provide: ActivatedRoute,
          useValue: {
            parent: opts.noParent ? undefined : parent,
            snapshot: {
              paramMap: convertToParamMap(opts.id ? { id: opts.id } : {}),
              queryParamMap: convertToParamMap(opts.query ?? {}),
            },
          },
        },
      ],
      schemas: [NO_ERRORS_SCHEMA],
    });
    const fixture = TestBed.createComponent(PlanEditor);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  beforeEach(() => {
    api = {
      get: vi.fn().mockReturnValue(of({ content: [PLAN()] })),
      post: vi.fn().mockReturnValue(of({})),
      put: vi.fn().mockReturnValue(of({})),
    };
    toast = { success: vi.fn() };
    router = { navigate: vi.fn().mockResolvedValue(true) };
  });

  it('starts a blank plan with defaults in create mode', () => {
    const editor = create();
    expect(editor.isEditing).toBe(false);
    expect(editor.title).toBe(`${NS}createTitle`);
    expect(api.get).not.toHaveBeenCalled();
    expect(editor.form.getRawValue()).toMatchObject({ durationDays: 90, price: 0, currency: 'INR', contactMode: 'UNLIMITED', active: true });
  });

  it('pre-fills from a tier template', () => {
    const template = PLAN_TEMPLATES[1];
    const editor = create({ query: { [PLAN_EDITOR_TEMPLATE_PARAM]: template.tier } });
    expect(editor.form.getRawValue()).toMatchObject({
      tier: 'GOLD',
      durationDays: template.durationDays,
      price: template.price,
      contactMode: 'LIMITED',
      contactCap: template.contactViews,
      recommended: true,
    });
    const platinum = create2({ [PLAN_EDITOR_TEMPLATE_PARAM]: 'PLATINUM' });
    expect(platinum.form.getRawValue().contactMode).toBe('UNLIMITED');
  });

  function create2(query: Record<string, string>): PlanEditor {
    TestBed.resetTestingModule();
    return create({ query });
  }

  it('a template with no contact views maps to none', () => {
    const original = PLAN_TEMPLATES[0].contactViews;
    (PLAN_TEMPLATES[0] as { contactViews: number }).contactViews = 0;
    try {
      const editor = create({ query: { [PLAN_EDITOR_TEMPLATE_PARAM]: 'SILVER' } });
      expect(editor.form.getRawValue().contactMode).toBe('NONE');
    } finally {
      (PLAN_TEMPLATES[0] as { contactViews: number }).contactViews = original;
    }
  });

  it('loads an existing plan for editing', () => {
    const editor = create({ id: 'p1' });
    expect(api.get).toHaveBeenCalledWith('/ops/subscription-plans', { page: 0, size: 100 });
    expect(editor.isEditing).toBe(true);
    expect(editor.loading).toBe(false);
    expect(editor.title).toBe(`${NS}editTitle`);
    expect(editor.form.getRawValue()).toMatchObject({
      name: 'Gold',
      tier: 'GOLD',
      contactMode: 'LIMITED',
      contactCap: 30,
      benefitsText: 'Line one\nLine two',
      active: false,
      price: 1500,
      listPrice: 2000,
      currency: 'INR',
    });
    expect(editor.benefitLineCount).toBe(2);
  });

  it('loads a plan whose price is still a legacy bare number, in the default currency', () => {
    api.get.mockReturnValue(of({ content: [PLAN({ price: 1500 as never, listPrice: null })] }));
    const editor = create({ id: 'p1' });
    expect(editor.form.getRawValue()).toMatchObject({ price: 1500, listPrice: null, currency: 'INR' });
  });

  it('maps unlimited and none contact views when loading', () => {
    api.get.mockReturnValue(of({ content: [PLAN({ contactViews: -1, tier: null, tagline: null, benefits: undefined as never })] }));
    const editor = create({ id: 'p1' });
    expect(editor.form.getRawValue()).toMatchObject({ contactMode: 'UNLIMITED', tier: '', tagline: '', benefitsText: '' });
    TestBed.resetTestingModule();
    api.get.mockReturnValue(of({ content: [PLAN({ contactViews: 0 })] }));
    const none = create({ id: 'p1' });
    expect(none.form.getRawValue()).toMatchObject({ contactMode: 'NONE', contactCap: 25 });
  });

  it('duplicates as an active copy with a copy name', () => {
    const editor = create({ query: { [PLAN_EDITOR_DUPLICATE_PARAM]: 'p1' } });
    expect(editor.isEditing).toBe(false);
    expect(editor.form.getRawValue().name).toBe(`${NS}copyOf`);
    expect(editor.form.getRawValue().active).toBe(true);
  });

  it('flags a plan that cannot be found, or fails to load', () => {
    const missing = create({ id: 'nope' });
    expect(missing.loadFailed).toBe(true);
    TestBed.resetTestingModule();
    api.get.mockReturnValue(throwError(() => new Error('x')));
    const failed = create({ id: 'p1' });
    expect(failed.loadFailed).toBe(true);
    expect(failed.loading).toBe(false);
  });

  it('previews the plan the form describes, with the discount', () => {
    const editor = create();
    editor.form.patchValue({ name: ' Gold ', price: 800, listPrice: 1000, tagline: '  ', benefitsText: 'A\n\n B ', contactMode: 'LIMITED', contactCap: 0, tier: 'GOLD' });
    expect(editor.preview).toMatchObject({
      id: 'preview',
      name: 'Gold',
      tagline: null,
      benefits: ['A', 'B'],
      contactViews: 1,
      price: { code: 'INR', value: 800 },
      listPrice: { code: 'INR', value: 1000 },
      discountPercent: 20,
      tier: 'GOLD',
    });
    editor.form.patchValue({ contactMode: 'NONE', listPrice: null });
    expect(editor.preview).toMatchObject({ contactViews: 0, listPrice: null, discountPercent: null });
  });

  it('creates a plan, toasts and goes back', () => {
    const editor = create();
    editor.form.patchValue({ name: 'Silver', price: 999 });
    editor.save();
    expect(api.post).toHaveBeenCalledWith('/ops/subscription-plans', expect.objectContaining({ name: 'Silver', price: { code: 'INR', value: 999 }, listPrice: null, contactViews: -1 }));
    expect(api.post.mock.calls[0][1]).not.toHaveProperty('active');
    expect(api.post.mock.calls[0][1]).not.toHaveProperty('currency');
    expect(toast.success).toHaveBeenCalledWith(`${NS}saved`);
    expect(router.navigate).toHaveBeenCalledWith(['..'], { relativeTo: parent });
    expect(editor.saving).toBe(false);
  });

  it('updates an existing plan including its active flag', () => {
    const editor = create({ id: 'p1' });
    editor.save();
    expect(api.put).toHaveBeenCalledWith('/ops/subscription-plans/p1', expect.objectContaining({ name: 'Gold', active: false, contactViews: 30, price: { code: 'INR', value: 1500 }, listPrice: { code: 'INR', value: 2000 } }));
  });

  it('shows the server message or a fallback when saving fails', () => {
    const editor = create();
    editor.form.patchValue({ name: 'S', price: 5 });
    api.post.mockReturnValueOnce(throwError(() => ({ error: { message: 'Duplicate name' } })));
    editor.save();
    expect(editor.saveError).toBe('Duplicate name');
    api.post.mockReturnValueOnce(throwError(() => ({})));
    editor.save();
    expect(editor.saveError).toBe(`${NS}saveFailed`);
    expect(editor.saving).toBe(false);
  });

  it('does not save an invalid form, too many benefit lines, or while saving', () => {
    const editor = create();
    editor.save();
    expect(api.post).not.toHaveBeenCalled();
    expect(editor.form.controls.name.touched).toBe(true);
    editor.form.patchValue({ name: 'S', price: 5, benefitsText: Array.from({ length: 13 }, (_, i) => `b${i}`).join('\n') });
    editor.save();
    expect(api.post).not.toHaveBeenCalled();
    editor.form.patchValue({ benefitsText: '' });
    editor.saving = true;
    editor.save();
    expect(api.post).not.toHaveBeenCalled();
  });

  it('falls back to the route itself when there is no parent route', () => {
    const editor = create({ noParent: true });
    editor.back();
    const [commands, extras] = router.navigate.mock.calls[0];
    expect(commands).toEqual(['..']);
    expect(extras.relativeTo).toBeDefined();
    expect(extras.relativeTo).not.toBe(parent);
  });
});
