import { CommonModule } from '@angular/common';
import { TestBed } from '@angular/core/testing';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { TranslateModule } from '@ngx-translate/core';
import { RouSharedLibModule } from 'rou-shared-lib';
import { franchiseDirectoryStub } from '../../../testing/franchise-admin.testing';
import { FranchiseCodePipe } from './franchise-code.pipe';
import { FranchiseDirectory } from './franchise-directory.service';
import { FranchisePicker } from './franchise-picker';

const OPTIONS = [
  { unitId: 'id-1', code: 'RBM-00001', label: 'RBM-00001' },
  { unitId: 'id-2', code: 'RBM-00002', label: 'RBM-00002 · PASUPU @ Guntur' },
];

async function setup(state: 'ready' | 'failed' | 'loading' = 'ready') {
  const directory = franchiseDirectoryStub(OPTIONS, state);
  await TestBed.configureTestingModule({
    declarations: [FranchisePicker, FranchiseCodePipe],
    imports: [CommonModule, FormsModule, ReactiveFormsModule, TranslateModule.forRoot(), RouSharedLibModule],
    providers: [{ provide: FranchiseDirectory, useValue: directory }],
  }).compileComponents();
  const fixture = TestBed.createComponent(FranchisePicker);
  const picker = fixture.componentInstance;
  const changes: string[] = [];
  let touched = 0;
  picker.registerOnChange((value) => changes.push(value));
  picker.registerOnTouched(() => touched++);
  fixture.detectChanges();
  return { fixture, picker, directory, changes, touched: () => touched };
}

describe('FranchisePicker', () => {
  it('asks the directory to read the franchises when it appears', async () => {
    const { directory } = await setup();
    expect(directory.load).toHaveBeenCalledTimes(1);
  });

  it('keeps the franchise id in the form, not the code, and marks the control touched', async () => {
    const { picker, changes, touched } = await setup();

    picker.pick('id-2');

    expect(changes).toEqual(['id-2']);
    expect(picker.value).toBe('id-2');
    expect(touched()).toBe(1);
  });

  it('reports an empty value when the choice is cleared', async () => {
    const { picker, changes } = await setup();
    picker.pick('id-1');

    picker.pick(null);

    expect(changes).toEqual(['id-1', '']);
    expect(picker.value).toBe('');
  });

  it('shows the value the form writes, and treats null as none', async () => {
    const { picker, changes } = await setup();

    picker.writeValue('id-1');
    expect(picker.value).toBe('id-1');
    picker.writeValue(null);
    expect(picker.value).toBe('');
    // Writing a value from the form is not a change made by the person.
    expect(changes).toEqual([]);
  });

  it('follows a disabled form control', async () => {
    const { picker } = await setup();

    picker.setDisabledState(true);
    expect(picker.disabled).toBe(true);
    picker.setDisabledState(false);
    expect(picker.disabled).toBe(false);
  });

  it('lets an id be typed, and a retry be asked for, when the franchises cannot be read', async () => {
    const { picker, directory, changes } = await setup('failed');

    picker.pick('typed-id');
    picker.retry();

    expect(changes).toEqual(['typed-id']);
    expect(directory.load).toHaveBeenCalledWith(true);
  });

  it('draws the select while the list is read or has failed without throwing', async () => {
    const loading = await setup('loading');
    expect(loading.fixture.nativeElement.querySelector('rou-searchable-select')).not.toBeNull();
    TestBed.resetTestingModule();

    const failed = await setup('failed');
    expect(failed.fixture.nativeElement.querySelector('rou-searchable-select')).not.toBeNull();
  });
});

describe('FranchiseCodePipe', () => {
  it('turns a franchise id into its code and leaves an unknown id as it is', async () => {
    await TestBed.configureTestingModule({
      providers: [{ provide: FranchiseDirectory, useValue: franchiseDirectoryStub(OPTIONS) }],
    }).compileComponents();
    const pipe = TestBed.runInInjectionContext(() => new FranchiseCodePipe());

    expect(pipe.transform('id-1')).toBe('RBM-00001');
    expect(pipe.transform('gone')).toBe('gone');
    expect(pipe.transform('')).toBe('');
    expect(pipe.transform(null)).toBe('');
    expect(pipe.transform(undefined)).toBe('');
  });
});
