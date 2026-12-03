import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router } from '@angular/router';
import { RouAppDialogService, RouNotificationService } from 'rou-shared-lib';
import { Subject, of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createComponent, host, refresh, textOf } from '../../testing/component-test.utils';
import { ProfileEdit } from './edit/profile-edit';
import { ProfileOverview } from './overview/profile-overview';
import { ProfilePhoto } from './photo/profile-photo';
import { ProfileDetail } from './profile.models';
import { ProfileService } from './profile.service';

// The first render of a screen compiles Material and the shared library; allow for a slow machine.
vi.setConfig({ testTimeout: 30_000 });

const PROFILE: ProfileDetail = {
  id: 'p1', fullName: 'Asha Rao', gender: 'FEMALE', dateOfBirth: '1996-04-12', maritalStatus: 'NEVER_MARRIED', heightCm: 165,
  annualIncome: { code: 'INR', value: 1200000 }, city: 'Pune', diet: 'VEGETARIAN', aboutMe: 'Hello there', photoIds: ['a', 'b'], reviewStatus: 'PENDING_REVIEW',
  completionPercentage: 80, emailVerified: true, phoneVerified: false, photoVerified: false,
};

const service = {
  mine: vi.fn(), create: vi.fn(), update: vi.fn(), options: vi.fn(), geoOptions: vi.fn(), uploadPhoto: vi.fn(), makePrimary: vi.fn(),
  deletePhoto: vi.fn(), photo: vi.fn(),
};
const dialog = { confirm: vi.fn() };
const toast = { success: vi.fn(), error: vi.fn(), info: vi.fn() };
const providers = [
  { provide: ProfileService, useValue: service },
  { provide: RouAppDialogService, useValue: dialog },
  { provide: RouNotificationService, useValue: toast },
];

beforeEach(() => {
  TestBed.resetTestingModule();
  for (const m of [...Object.values(service), dialog.confirm, toast.success, toast.error, toast.info]) m.mockReset();
  service.mine.mockReturnValue(of(PROFILE));
  service.options.mockReturnValue(of(['A', 'B']));
  service.geoOptions.mockReturnValue(of({ states: [], cities: [] }));
});

describe('ProfileOverview', () => {
  let fixture: ComponentFixture<ProfileOverview>;
  let cmp: ProfileOverview;

  function open(): void {
    fixture = createComponent(ProfileOverview, { providers });
    cmp = fixture.componentInstance;
    refresh(fixture);
  }
  const file = (name: string, type: string, size = 100) => new File([new Uint8Array(size)], name, { type });

  it('opens on the photos tab for /profile?tab=photos and ignores an unknown tab', () => {
    const withTab = (tab: string | null) => {
      TestBed.resetTestingModule();
      fixture = createComponent(ProfileOverview, {
        providers: [...providers, { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: { get: () => tab } } } }],
      });
      cmp = fixture.componentInstance;
      refresh(fixture);
    };
    withTab('photos');
    expect(cmp.tab).toBe('photos');
    withTab('preferences');
    expect(cmp.tab).toBe('details');
    withTab(null);
    expect(cmp.tab).toBe('details');
  });

  it('shows the profile with status, completion, verification and every detail', () => {
    open();
    expect(textOf(host(fixture).querySelector('.profile-summary__head h2'))).toContain('Asha Rao');
    expect(textOf(host(fixture).querySelector('.profile-badge'))).toBe('Under review');
    expect(host(fixture).querySelector('.profile-summary__note')).not.toBeNull();
    expect(cmp.verifiedCount).toBe(1);
    expect(cmp.age).toBeGreaterThan(20);
    expect(textOf(host(fixture).querySelector('.profile-about'))).toBe('Hello there');
    expect(host(fixture).querySelectorAll('.profile-tile').length).toBe(cmp.sections.length);
  });

  it('formats values: coded values are translated, numbers carry units, blanks are dashes', () => {
    open();
    expect(cmp.valueOf('city')).toBe('Pune');
    expect(cmp.valueOf('heightCm')).toContain('165');
    expect(cmp.valueOf('annualIncome')).toContain('12,00,000');
    expect(cmp.valueOf('diet', 'Diet')).not.toBe('VEGETARIAN');
    expect(cmp.valueOf('diet', 'Diet')).not.toMatch(/^customerApp/);
    expect(cmp.valueOf('gothram')).toBe('—');
    expect(cmp.valueOf('nonexistent')).toBe('—');
  });

  it('shows the rejected note and an invitation to create when there is no profile', () => {
    service.mine.mockReturnValue(of({ ...PROFILE, reviewStatus: 'REJECTED', aboutMe: null }));
    open();
    expect(textOf(host(fixture).querySelector('.profile-summary__note'))).toBeTruthy();
    expect(host(fixture).querySelector('.profile-about')).toBeNull();

    TestBed.resetTestingModule();
    service.mine.mockReturnValue(of(null));
    open();
    expect(host(fixture).querySelector('.profile-card--empty')).not.toBeNull();
    expect(cmp.verifiedCount).toBe(0);
    expect(cmp.age).toBeNull();
  });

  it('shows a retryable error when the profile fails to load', () => {
    service.mine.mockReturnValueOnce(throwError(() => new Error('x')));
    open();
    expect(host(fixture).querySelector('[role="alert"]')).not.toBeNull();
    (host(fixture).querySelector('.cu-alert__btn') as HTMLButtonElement).click();
    refresh(fixture);
    expect(cmp.profile).not.toBeNull();
  });

  it('switches between the details tab and the photos tab, ignoring link tabs', () => {
    open();
    cmp.select('photos');
    refresh(fixture);
    expect(host(fixture).querySelector('.profile-photos')).not.toBeNull();
    expect(host(fixture).querySelector('.profile-summary')).toBeNull();
    cmp.select('preferences');
    expect(cmp.tab).toBe('photos');
    cmp.select('details');
    expect(cmp.tab).toBe('details');
  });

  it('offers the shared drop area for photos, uploads what is dropped, and turns it off at the photo limit', async () => {
    service.uploadPhoto.mockReturnValue(of(undefined));
    open();
    cmp.select('photos');
    refresh(fixture);
    const zone = host(fixture).querySelector('rou-file-drop .rou-drop') as HTMLElement;
    expect(zone).not.toBeNull();
    expect((host(fixture).querySelector('input#profile-photos') as HTMLInputElement).multiple).toBe(true);
    const event = new Event('drop', { cancelable: true });
    Object.defineProperty(event, 'dataTransfer', { value: { files: [file('d.jpg', 'image/jpeg')] } });
    zone.dispatchEvent(event);
    await vi.waitFor(() => expect(service.uploadPhoto).toHaveBeenCalledTimes(1));

    service.mine.mockReturnValue(of({ ...PROFILE, photoIds: ['1', '2', '3', '4', '5', '6'] }));
    cmp.load();
    refresh(fixture);
    expect(host(fixture).querySelector('.rou-drop--disabled')).not.toBeNull();
  });

  it('makes a photo primary', () => {
    service.makePrimary.mockReturnValue(of(undefined));
    open();
    cmp.select('photos');
    refresh(fixture);
    expect(host(fixture).querySelectorAll('.profile-photos__item')).toHaveLength(2);
    expect(host(fixture).querySelector('.profile-photos__primary')).not.toBeNull();
    cmp.makePrimary('b');
    expect(service.makePrimary).toHaveBeenCalledWith('b');
    expect(toast.success).toHaveBeenCalled();
    expect(cmp.busy).toBe(false);
  });

  it('reports a failed photo action', () => {
    service.makePrimary.mockReturnValue(throwError(() => new Error('x')));
    open();
    cmp.makePrimary('b');
    expect(toast.error).toHaveBeenCalled();
  });

  it('removes a photo only after confirmation', () => {
    service.deletePhoto.mockReturnValue(of(undefined));
    open();
    dialog.confirm.mockReturnValueOnce(of(false));
    cmp.remove('a');
    expect(service.deletePhoto).not.toHaveBeenCalled();
    dialog.confirm.mockReturnValueOnce(of(true));
    cmp.remove('a');
    expect(service.deletePhoto).toHaveBeenCalledWith('a');
  });

  it('uploads good photos and rejects the wrong type, size and number', async () => {
    service.uploadPhoto.mockImplementation(() => of('new'));
    open();
    cmp.onPhotosPicked([file('ok.jpg', 'image/jpeg'), file('bad.gif', 'image/gif'), file('big.png', 'image/png', 6 * 1024 * 1024)]);
    await vi.waitFor(() => expect(toast.info).toHaveBeenCalled());
    expect(service.uploadPhoto).toHaveBeenCalledTimes(1);
    expect(toast.error).toHaveBeenCalledTimes(2);
    expect(cmp.busy).toBe(false);
  });

  it('refuses photos beyond the limit and reports a failed upload', async () => {
    service.mine.mockReturnValue(of({ ...PROFILE, photoIds: ['1', '2', '3', '4', '5', '6'] }));
    open();
    cmp.onPhotosPicked([file('x.jpg', 'image/jpeg')]);
    await vi.waitFor(() => expect(toast.info).toHaveBeenCalled());
    expect(service.uploadPhoto).not.toHaveBeenCalled();
    expect(toast.error).toHaveBeenCalledTimes(1);

    toast.info.mockReset();
    toast.error.mockReset();
    service.mine.mockReturnValue(of(PROFILE));
    cmp.load();
    service.uploadPhoto.mockReturnValue(throwError(() => new Error('x')));
    cmp.onPhotosPicked([file('x.jpg', 'image/jpeg')]);
    await vi.waitFor(() => expect(toast.info).toHaveBeenCalled());
    expect(toast.error).toHaveBeenCalledTimes(1);
  });

  it('handles an empty pick', async () => {
    open();
    cmp.onPhotosPicked([]);
    await vi.waitFor(() => expect(toast.info).toHaveBeenCalled());
    expect(service.uploadPhoto).not.toHaveBeenCalled();
  });
});

describe('ProfileEdit', () => {
  let fixture: ComponentFixture<ProfileEdit>;
  let cmp: ProfileEdit;
  let navigate: ReturnType<typeof vi.fn>;

  function open(): void {
    fixture = createComponent(ProfileEdit, { providers });
    navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true) as never;
    cmp = fixture.componentInstance;
    refresh(fixture);
  }

  it('creates a profile when the member has none, validating the required fields first', () => {
    service.mine.mockReturnValue(of(null));
    service.create.mockReturnValue(of(PROFILE));
    open();
    expect(cmp.isEdit).toBe(false);
    expect(textOf(host(fixture).querySelector('rou-page-header, .edit'))).toBeTruthy();
    cmp.save();
    expect(service.create).not.toHaveBeenCalled();
    refresh(fixture);
    expect(host(fixture).querySelectorAll('.field-error').length).toBeGreaterThan(2);

    cmp.form.patchValue({ fullName: 'New Member', gender: 'MALE', dateOfBirth: '1990-01-01', maritalStatus: 'NEVER_MARRIED', city: ' Chennai ' });
    cmp.save();
    expect(service.create).toHaveBeenCalledWith(expect.objectContaining({ fullName: 'New Member', gender: 'MALE', city: 'Chennai' }));
    expect(toast.success).toHaveBeenCalled();
    expect(navigate).toHaveBeenCalledWith('/profile');
  });

  it('loads the existing profile into the form and updates it', () => {
    service.update.mockReturnValue(of(PROFILE));
    open();
    expect(cmp.isEdit).toBe(true);
    expect(cmp.control('fullName').value).toBe('Asha Rao');
    expect(cmp.suggestions['religion']).toEqual(['A', 'B']);
    expect(host(fixture).querySelectorAll('datalist option').length).toBeGreaterThan(0);
    cmp.save();
    expect(service.update).toHaveBeenCalledWith(expect.objectContaining({ fullName: 'Asha Rao', heightCm: 165 }));
    expect(service.create).not.toHaveBeenCalled();
  });

  it('shows a save error and stays on the page', () => {
    service.update.mockReturnValue(throwError(() => new Error('x')));
    open();
    cmp.save();
    refresh(fixture);
    expect(cmp.errorKey).toBe('customerApp.profile.errors.save');
    expect(host(fixture).querySelector('.edit__state--error')).not.toBeNull();
    expect(navigate).not.toHaveBeenCalled();
    expect(cmp.saving).toBe(false);
  });

  it('ignores a second save while one is in flight', () => {
    const pending = new Subject<ProfileDetail>();
    service.update.mockReturnValue(pending);
    open();
    cmp.save();
    cmp.save();
    expect(service.update).toHaveBeenCalledTimes(1);
    pending.complete();
  });

  it('flags out-of-range numbers and counts the about-me text', () => {
    open();
    cmp.form.patchValue({ heightCm: 10, annualIncome: { code: 'INR', value: -5 }, aboutMe: 'abc' });
    cmp.form.markAllAsTouched();
    refresh(fixture);
    expect(cmp.control('heightCm').invalid).toBe(true);
    expect(cmp.control('annualIncome').invalid).toBe(true);
    expect(cmp.aboutLength).toBe(3);
    cmp.save();
    expect(service.update).not.toHaveBeenCalled();
  });

  it('shows an error when the profile cannot be loaded', () => {
    service.mine.mockReturnValue(throwError(() => new Error('x')));
    open();
    expect(cmp.failed).toBe(true);
    expect(host(fixture).querySelector('form')).toBeNull();
    expect(host(fixture).querySelector('[role="alert"]')).not.toBeNull();
  });
});

describe('ProfilePhoto', () => {
  let fixture: ComponentFixture<ProfilePhoto>;
  let cmp: ProfilePhoto;
  let create: ReturnType<typeof vi.fn>;
  let revoke: ReturnType<typeof vi.fn>;

  function open(profileId: string | null, photoId: string | null): void {
    fixture = createComponent(ProfilePhoto, { providers });
    cmp = fixture.componentInstance;
    fixture.componentRef.setInput('profileId', profileId);
    fixture.componentRef.setInput('photoId', photoId);
    fixture.componentRef.setInput('alt', 'Asha');
    refresh(fixture);
  }

  beforeEach(() => {
    create = vi.fn(() => 'blob:abc');
    revoke = vi.fn();
    URL.createObjectURL = create as never;
    URL.revokeObjectURL = revoke as never;
  });

  it('fetches the photo with the member\'s token and shows it from an object URL', () => {
    service.photo.mockReturnValue(of(new Blob(['x'])));
    open('p1', 'ph1');
    expect(service.photo).toHaveBeenCalledWith('p1', 'ph1');
    refresh(fixture);
    const img = host(fixture).querySelector('img') as HTMLImageElement;
    expect(img.getAttribute('src')).toBe('blob:abc');
    expect(img.alt).toBe('Asha');
  });

  it('releases the object URL when the photo changes or the component goes away', () => {
    service.photo.mockReturnValue(of(new Blob(['x'])));
    open('p1', 'ph1');
    fixture.componentRef.setInput('photoId', 'ph2');
    refresh(fixture);
    expect(revoke).toHaveBeenCalledWith('blob:abc');
    fixture.destroy();
    expect(revoke).toHaveBeenCalledTimes(2);
  });

  it('shows a placeholder without fetching when there is no photo', () => {
    open('p1', null);
    expect(service.photo).not.toHaveBeenCalled();
    expect(host(fixture).querySelector('.profile-photo--empty')).not.toBeNull();
    expect(cmp.failed).toBe(false);
  });

  it('shows a failure placeholder when the photo cannot be fetched', () => {
    service.photo.mockReturnValue(throwError(() => new Error('x')));
    open('p1', 'ph1');
    refresh(fixture);
    expect(cmp.failed).toBe(true);
    expect(host(fixture).querySelector('.profile-photo--failed')).not.toBeNull();
  });
});

describe('ProfileEdit where you live', () => {
  const geo = {
    states: [{ value: 'Karnataka', parent: 'India' }, { value: 'Bagmati', parent: 'Nepal' }],
    cities: [{ value: 'Mysuru', parent: 'Karnataka' }, { value: 'Kathmandu', parent: 'Bagmati' }],
  };
  let fixture: ComponentFixture<ProfileEdit>;
  let cmp: ProfileEdit;

  function open(): void {
    service.geoOptions.mockReturnValue(of(geo));
    fixture = createComponent(ProfileEdit, { providers });
    vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    cmp = fixture.componentInstance;
    refresh(fixture);
  }

  it('suggests the states of the chosen country and the cities of the chosen state', () => {
    service.mine.mockReturnValue(of(null));
    open();
    expect(cmp.suggestions['state']).toEqual([]);

    cmp.form.patchValue({ country: 'India' });
    expect(cmp.suggestions['state']).toEqual(['Karnataka']);
    cmp.form.patchValue({ state: 'Karnataka' });
    expect(cmp.suggestions['city']).toEqual(['Mysuru']);
    refresh(fixture);
    expect(host(fixture).querySelectorAll('#pf-city-list option').length).toBe(1);
  });

  it('clears the state and city when the country is changed, but keeps a saved address when the profile loads', () => {
    service.mine.mockReturnValue(of({ ...PROFILE, country: 'India', state: 'Karnataka', city: 'Mysuru' }));
    open();
    expect(cmp.control('city').value).toBe('Mysuru');
    expect(cmp.suggestions['city']).toEqual(['Mysuru']);

    cmp.form.patchValue({ country: 'Nepal' });
    expect(cmp.control('state').value).toBe('');
    expect(cmp.control('city').value).toBe('');
    expect(cmp.suggestions['state']).toEqual(['Bagmati']);
  });

  it('still accepts a place that is not listed', () => {
    service.mine.mockReturnValue(of(null));
    service.create.mockReturnValue(of(PROFILE));
    open();
    cmp.form.patchValue({ fullName: 'Ana', gender: 'FEMALE', dateOfBirth: '1990-01-01', maritalStatus: 'NEVER_MARRIED', country: 'Atlantis', state: 'Deep', city: 'Reef' });
    cmp.save();
    expect(service.create).toHaveBeenCalledWith(expect.objectContaining({ country: 'Atlantis', state: 'Deep', city: 'Reef' }));
  });

  it('offers the gothram, nakshatra and country lists as suggestions', () => {
    service.mine.mockReturnValue(of(null));
    open();
    for (const control of ['gothram', 'nakshatra', 'country']) {
      expect(cmp.suggestions[control]).toEqual(['A', 'B']);
    }
    expect(host(fixture).querySelector('#pf-gothram-list')).not.toBeNull();
    expect(host(fixture).querySelector('#pf-nakshatra-list')).not.toBeNull();
    expect(host(fixture).querySelector('#pf-country-list')).not.toBeNull();
  });
});
