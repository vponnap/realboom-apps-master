import { TestBed } from '@angular/core/testing';
import { TranslateService } from '@ngx-translate/core';
import { RouAppDialogService } from 'rou-shared-lib';
import { of } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { AppDialogService } from './app-dialog-service';

describe('AppDialogService', () => {
  const confirm = vi.fn();
  const form = vi.fn();
  let service: AppDialogService;

  beforeEach(() => {
    confirm.mockReset();
    form.mockReset();
    TestBed.configureTestingModule({
      providers: [
        { provide: RouAppDialogService, useValue: { confirm, form } },
        { provide: TranslateService, useValue: { instant: (k: string) => `t:${k}` } },
      ],
    });
    service = TestBed.inject(AppDialogService);
  });

  it('a plain confirm resolves an empty string when accepted and null when cancelled', () => {
    confirm.mockReturnValueOnce(of(true)).mockReturnValueOnce(of(false));
    const results: unknown[] = [];
    service.confirm({ title: 'T', message: 'M' }).subscribe((v) => results.push(v));
    service.confirm({ title: 'T', message: 'M' }).subscribe((v) => results.push(v));
    expect(results).toEqual(['', null]);
    expect(form).not.toHaveBeenCalled();
    const sent = confirm.mock.calls[0][0];
    expect(sent).toMatchObject({ title: 'T', message: 'M', variant: 'primary', confirmText: 't:matrimonyOps.shared.dialog.confirm' });
  });

  it('a notes confirm returns the trimmed notes, or null when cancelled', () => {
    form.mockReturnValueOnce(of({ notes: '  because  ' })).mockReturnValueOnce(of(null)).mockReturnValueOnce(of({}));
    const results: unknown[] = [];
    const data = { title: 'T', message: 'M', withNotes: true, notesRequired: true, destructive: true, confirmLabel: 'Go', cancelLabel: 'No', icon: 'i' };
    service.confirm(data).subscribe((v) => results.push(v));
    service.confirm(data).subscribe((v) => results.push(v));
    service.confirm(data).subscribe((v) => results.push(v));
    expect(results).toEqual(['because', null, '']);
    const sent = form.mock.calls[0][0];
    expect(sent).toMatchObject({ variant: 'danger', confirmText: 'Go', cancelText: 'No', icon: 'i' });
    expect(sent.fields).toEqual([{ key: 'notes', label: 't:matrimonyOps.shared.dialog.notes', type: 'textarea', required: true }]);
  });

  it('confirmWithSelection returns the notes and the picked option', () => {
    form.mockReturnValueOnce(of({ notes: ' n ', selected: 'A' })).mockReturnValueOnce(of({ selected: '' })).mockReturnValueOnce(of(null));
    const results: unknown[] = [];
    const data = {
      title: 'T',
      message: 'M',
      selectOptions: [{ value: 'A', label: 'Alpha' }],
      selectLabel: 'Pick',
      selectRequired: true,
      withNotes: true,
      notesLabel: 'Why',
    };
    for (let i = 0; i < 3; i++) service.confirmWithSelection(data).subscribe((v) => results.push(v));
    expect(results).toEqual([{ notes: 'n', selected: 'A' }, { notes: '', selected: undefined }, null]);
    const fields = form.mock.calls[0][0].fields;
    expect(fields[0]).toMatchObject({ key: 'selected', label: 'Pick', type: 'select', required: true, placeholderOption: 't:matrimonyOps.shared.dialog.selectPlaceholder' });
    expect(fields[1]).toMatchObject({ key: 'notes', label: 'Why' });
  });

  it('uses the default select label when none is given', () => {
    form.mockReturnValue(of(null));
    service.confirmWithSelection({ title: 'T', message: 'M', selectOptions: [] }).subscribe();
    expect(form.mock.calls[0][0].fields[0].label).toBe('t:matrimonyOps.shared.dialog.chooseOption');
  });
});
