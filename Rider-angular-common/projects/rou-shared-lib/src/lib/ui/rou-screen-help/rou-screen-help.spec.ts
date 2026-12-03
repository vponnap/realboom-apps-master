import { ComponentFixture, TestBed } from '@angular/core/testing';
import { RouSharedLibModule } from '../../rou-shared-lib.module';
import { RouScreenHelp } from './rou-screen-help';
import {
  ROU_SCREEN_HELP_COLLAPSED_PREFIX,
  ROU_SCREEN_HELP_DEFAULT_TEXTS,
  ROU_SCREEN_HELP_TEXTS,
  RouScreenHelpContent,
  RouScreenHelpTexts,
} from './rou-screen-help.texts';

const HELP: Record<string, RouScreenHelpContent> = {
  users: { what: 'Manage users.', steps: ['Search', 'Open', 'Save'], tip: 'Changes apply at next sign-in.' },
  bare: { what: 'Only the what.', steps: [], tip: '' },
  empty: { what: '', steps: ['x'], tip: 'y' },
};

describe('RouScreenHelp', () => {
  let fixture: ComponentFixture<RouScreenHelp>;
  let el: HTMLElement;

  function create(screen: string, texts: RouScreenHelpTexts | null = { title: () => 'How it works', read: (s) => HELP[s] ?? null }) {
    TestBed.configureTestingModule({
      imports: [RouSharedLibModule],
      providers: texts ? [{ provide: ROU_SCREEN_HELP_TEXTS, useValue: texts }] : [],
    });
    fixture = TestBed.createComponent(RouScreenHelp);
    el = fixture.nativeElement;
    fixture.componentRef.setInput('screen', screen);
    fixture.detectChanges();
  }

  const q = (sel: string) => el.querySelector<HTMLElement>(sel);

  beforeEach(() => localStorage.clear());
  afterEach(() => {
    vi.restoreAllMocks();
    localStorage.clear();
  });

  it('shows what, steps and tip for a screen with help, open by default', () => {
    create('users');
    expect(q('.rsh__toggle span')?.textContent).toBe('How it works');
    expect(q('.rsh__toggle')?.getAttribute('aria-expanded')).toBe('true');
    expect(q('.rsh__what')?.textContent).toBe('Manage users.');
    expect(Array.from(el.querySelectorAll('.rsh__steps li')).map((li) => li.textContent)).toEqual(['Search', 'Open', 'Save']);
    expect(q('.rsh__tip')?.textContent?.trim()).toBe('Changes apply at next sign-in.');
    expect(q('.bi-chevron-up')).not.toBeNull();
  });

  it('leaves out the steps list and tip when they are empty', () => {
    create('bare');
    expect(q('.rsh__what')?.textContent).toBe('Only the what.');
    expect(q('.rsh__steps')).toBeNull();
    expect(q('.rsh__tip')).toBeNull();
  });

  it('shows nothing for a screen without help or with an empty "what"', () => {
    create('unknown');
    expect(q('.rsh')).toBeNull();
    fixture.componentRef.setInput('screen', 'empty');
    fixture.detectChanges();
    expect(q('.rsh')).toBeNull();
  });

  it('shows nothing with the default texts (no app provider)', () => {
    create('users', null);
    expect(q('.rsh')).toBeNull();
    expect(fixture.componentInstance.title).toBe(ROU_SCREEN_HELP_DEFAULT_TEXTS.title());
  });

  it('closes and reopens on toggle, remembering the choice per screen', () => {
    create('users');
    q('.rsh__toggle')!.click();
    fixture.detectChanges();
    expect(q('.rsh')?.classList).toContain('rsh--closed');
    expect(q('.rsh__body')).toBeNull();
    expect(q('.rsh__toggle')?.getAttribute('aria-expanded')).toBe('false');
    expect(q('.bi-chevron-down')).not.toBeNull();
    expect(localStorage.getItem(ROU_SCREEN_HELP_COLLAPSED_PREFIX + 'users')).toBe('1');

    q('.rsh__toggle')!.click();
    fixture.detectChanges();
    expect(q('.rsh__body')).not.toBeNull();
    expect(localStorage.getItem(ROU_SCREEN_HELP_COLLAPSED_PREFIX + 'users')).toBeNull();
  });

  it('starts closed when the person closed it before on that screen', () => {
    localStorage.setItem(ROU_SCREEN_HELP_COLLAPSED_PREFIX + 'users', '1');
    create('users');
    expect(fixture.componentInstance.closed).toBe(true);
    expect(q('.rsh__body')).toBeNull();
  });

  it('still works when storage is unavailable (reads as open, toggles for this view only)', () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => { throw new Error('blocked'); });
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => { throw new Error('blocked'); });
    create('users');
    expect(fixture.componentInstance.closed).toBe(false);
    fixture.componentInstance.toggle();
    expect(fixture.componentInstance.closed).toBe(true);
  });
});
