import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { Observable, Subject, of, throwError } from 'rxjs';
import { RouSharedLibModule } from '../../rou-shared-lib.module';
import { ROU_LOOKUP_DEFAULT_TEXTS, ROU_LOOKUP_TEXTS, RouLookupTexts } from '../rou-lookup.texts';
import { RouLookupConfig, RouLookupDialog, RouPickerPage } from './rou-lookup-dialog';

interface User {
  id: string;
  name: string;
  email?: string | null;
  org?: { city: string } | null;
}

const ANA: User = { id: 'u1', name: 'Ana Maria Lopez', email: 'ana@x.io', org: { city: 'Pune' } };
const BOB: User = { id: 'u2', name: 'bob', email: null, org: null };
const CY: User = { id: 'u3', name: 'Cy Young', email: 'cy@x.io' };

describe('RouLookupDialog', () => {
  let fixture: ComponentFixture<RouLookupDialog<User>>;
  let comp: RouLookupDialog<User>;
  let el: HTMLElement;
  let close: ReturnType<typeof vi.fn>;
  let fetch: ReturnType<typeof vi.fn>;

  function create(config: Partial<RouLookupConfig<User>> = {}, texts?: RouLookupTexts): void {
    close = vi.fn();
    fetch = fetch ?? vi.fn(() => of({ items: [ANA, BOB], total: 2 }));
    const data: RouLookupConfig<User> = {
      title: 'Select users',
      columns: [
        { key: 'name', label: 'Name' },
        { key: 'email', label: 'Email' },
        { key: 'org.city', label: 'City' },
      ],
      idOf: (u) => u.id,
      fetch: fetch as unknown as RouLookupConfig<User>['fetch'],
      ...config,
    };
    TestBed.configureTestingModule({
      imports: [RouSharedLibModule],
      providers: [
        { provide: MatDialogRef, useValue: { close } },
        { provide: MAT_DIALOG_DATA, useValue: data },
        ...(texts ? [{ provide: ROU_LOOKUP_TEXTS, useValue: texts }] : []),
      ],
    });
    fixture = TestBed.createComponent(RouLookupDialog<User>);
    comp = fixture.componentInstance;
    el = fixture.nativeElement;
    fixture.detectChanges();
  }

  const q = <E extends HTMLElement = HTMLElement>(sel: string) => el.querySelector<E>(sel);
  const all = (sel: string) => Array.from(el.querySelectorAll<HTMLElement>(sel));
  const names = () => all('.lookup__row:not(.lookup__row--skeleton) .lookup__name').map((n) => n.textContent?.trim());
  const typeQuery = (value: string) => {
    const input = q<HTMLInputElement>('.lookup__search input')!;
    input.value = value;
    input.dispatchEvent(new Event('input'));
  };

  beforeEach(() => {
    vi.useFakeTimers();
    fetch = undefined as unknown as ReturnType<typeof vi.fn>;
  });
  afterEach(() => vi.useRealTimers());

  describe('loading the first page', () => {
    it('fetches page 0 with an empty query and the default page size, then renders the rows', () => {
      create();
      expect(fetch).toHaveBeenCalledWith('', 0, 10);
      expect(names()).toEqual(['Ana Maria Lopez', 'bob']);
      expect(q('.lookup__total')?.textContent).toBe('2');
      expect(q('.lookup__heading h2')?.textContent).toBe('Select users');
      expect(q('.lookup__heading p')).toBeNull();
      expect(comp.texts).toBe(ROU_LOOKUP_DEFAULT_TEXTS);
    });

    it('shows the avatar initials and the other columns joined as a detail line', () => {
      create();
      const rows = all('.lookup__row');
      expect(rows[0].querySelector('.lookup__avatar')?.textContent).toBe('AL');
      expect(rows[0].querySelector('.lookup__meta')?.textContent).toBe('ana@x.io  ·  Pune');
      expect(rows[1].querySelector('.lookup__avatar')?.textContent).toBe('B');
      expect(rows[1].querySelector('.lookup__meta')).toBeNull();
    });

    it('uses the configured page size, subtitle and placeholder', () => {
      create({ pageSize: 25, subtitle: 'Tick people', searchPlaceholder: 'Find a user' });
      expect(fetch).toHaveBeenCalledWith('', 0, 25);
      expect(q('.lookup__heading p')?.textContent).toBe('Tick people');
      expect(q<HTMLInputElement>('.lookup__search input')?.placeholder).toBe('Find a user');
    });

    it('falls back to the default search placeholder', () => {
      create();
      expect(q<HTMLInputElement>('.lookup__search input')?.placeholder).toBe('Search...');
    });

    it('shows skeleton rows while the first page is in flight', () => {
      const pending = new Subject<RouPickerPage<User>>();
      fetch = vi.fn(() => pending);
      create();
      expect(comp.isLoading).toBe(true);
      expect(all('.lookup__row--skeleton').length).toBe(5);
      pending.next({ items: [CY], total: 1 });
      fixture.detectChanges();
      expect(all('.lookup__row--skeleton').length).toBe(0);
      expect(names()).toEqual(['Cy Young']);
    });

    it('shows the empty state when nothing matches', () => {
      fetch = vi.fn(() => of({ items: [], total: 0 }));
      create();
      expect(q('.lookup__state p')?.textContent).toBe('No matching records.');
      expect(q('.lookup__list')).toBeNull();
    });

    it('treats a missing items array and total as no rows and an unknown total', () => {
      fetch = vi.fn(() => of({} as RouPickerPage<User>));
      create();
      expect(comp.rows).toEqual([]);
      expect(comp.total).toBeNull();
      expect(q('.lookup__total')).toBeNull();
    });
  });

  describe('errors', () => {
    it('shows the server detail and reloads the same page on retry', () => {
      fetch = vi.fn()
        .mockReturnValueOnce(throwError(() => ({ error: { detail: 'Search is down' } })))
        .mockReturnValue(of({ items: [CY], total: 1 }));
      create();
      expect(comp.hasError).toBe(true);
      expect(q('.lookup__state--error p')?.textContent).toBe('Failed to load data.');
      expect(q('.lookup__state--error small')?.textContent).toBe('Search is down');
      expect(q('rou-table-footer')).toBeNull();
      expect(q('.lookup__total')).toBeNull();

      q<HTMLButtonElement>('.lookup__retry')!.click();
      fixture.detectChanges();
      expect(fetch).toHaveBeenLastCalledWith('', 0, 10);
      expect(comp.hasError).toBe(false);
      expect(names()).toEqual(['Cy Young']);
    });

    it('uses the server message when there is no detail, and nothing when the error has no body', () => {
      fetch = vi.fn(() => throwError(() => ({ error: { message: 'Bad gateway' } })));
      create();
      expect(comp.errorMessage).toBe('Bad gateway');

      fetch.mockReturnValue(throwError(() => new Error('network')));
      comp.retry();
      fixture.detectChanges();
      expect(comp.errorMessage).toBe('');
      expect(q('.lookup__state--error small')).toBeNull();

      fetch.mockReturnValue(throwError(() => null));
      comp.retry();
      expect(comp.errorMessage).toBe('');
    });
  });

  describe('searching', () => {
    it('debounces typing and searches the trimmed text from page 0', () => {
      create();
      fetch.mockClear();
      typeQuery('  ana ');
      expect(comp.query).toBe('  ana ');
      vi.advanceTimersByTime(299);
      expect(fetch).not.toHaveBeenCalled();
      vi.advanceTimersByTime(1);
      expect(fetch).toHaveBeenCalledWith('ana', 0, 10);
    });

    it('does not search again for the same trimmed text', () => {
      create();
      fetch.mockClear();
      typeQuery('ana');
      vi.advanceTimersByTime(300);
      typeQuery('ana ');
      vi.advanceTimersByTime(300);
      expect(fetch).toHaveBeenCalledTimes(1);
    });

    it('drops the answer of an older request when a newer one starts', () => {
      const first = new Subject<RouPickerPage<User>>();
      const second = new Subject<RouPickerPage<User>>();
      fetch = vi.fn().mockReturnValueOnce(of({ items: [], total: 0 })).mockReturnValueOnce(first).mockReturnValueOnce(second);
      create();
      typeQuery('a');
      vi.advanceTimersByTime(300);
      typeQuery('an');
      vi.advanceTimersByTime(300);
      first.next({ items: [BOB], total: 1 });
      second.next({ items: [ANA], total: 1 });
      fixture.detectChanges();
      expect(names()).toEqual(['Ana Maria Lopez']);
    });

    it('asks for more characters below the minimum length and does not call the server', () => {
      create({ minQueryLength: 3 });
      expect(fetch).not.toHaveBeenCalled();
      expect(comp.tooShort).toBe(true);
      expect(q('.lookup__state p')?.textContent).toBe('Type at least 3 characters to search.');
      expect(q('rou-table-footer')).toBeNull();

      typeQuery('an');
      vi.advanceTimersByTime(300);
      expect(fetch).not.toHaveBeenCalled();

      typeQuery('ana');
      vi.advanceTimersByTime(300);
      fixture.detectChanges();
      expect(fetch).toHaveBeenCalledWith('ana', 0, 10);
      expect(names()).toEqual(['Ana Maria Lopez', 'bob']);
    });

    it('stops listening once destroyed', () => {
      create();
      fetch.mockClear();
      typeQuery('x');
      fixture.destroy();
      vi.advanceTimersByTime(300);
      expect(fetch).not.toHaveBeenCalled();
    });
  });

  describe('paging', () => {
    it('moves to another page and changes the size through the footer', () => {
      fetch = vi.fn(() => of({ items: [ANA, BOB], total: 30 }));
      create({ pageSize: 2 });
      expect(comp.hasMore).toBe(true);
      const next = all('.table-footer__btn')[2] as HTMLButtonElement;
      next.click();
      expect(fetch).toHaveBeenLastCalledWith('', 1, 2);
      expect(comp.page).toBe(1);

      fixture.detectChanges();
      const select = q<HTMLSelectElement>('.table-footer__size-select')!;
      select.value = '25';
      select.dispatchEvent(new Event('change'));
      expect(comp.size).toBe(25);
      expect(fetch).toHaveBeenLastCalledWith('', 0, 25);
    });

    it('goTo and resize search the current trimmed query', () => {
      create();
      comp.query = ' bo ';
      comp.goTo(3);
      expect(fetch).toHaveBeenLastCalledWith('bo', 3, 10);
      comp.resize(50);
      expect(fetch).toHaveBeenLastCalledWith('bo', 0, 50);
    });

    it('knows whether more pages exist from the total, or from a full page when the total is unknown', () => {
      create({ pageSize: 2 });
      comp.total = 4; comp.page = 1;
      expect(comp.hasMore).toBe(false);
      comp.total = 5;
      expect(comp.hasMore).toBe(true);
      comp.total = null; comp.rows = [ANA, BOB];
      expect(comp.hasMore).toBe(true);
      comp.rows = [ANA];
      expect(comp.hasMore).toBe(false);
    });
  });

  describe('single select', () => {
    it('confirms the clicked row straight away and has no confirm button', () => {
      create();
      expect(q('.lookup__confirm')).toBeNull();
      expect(q('.lookup__chips')).toBeNull();
      all('.lookup__row')[1].click();
      expect(close).toHaveBeenCalledWith([BOB]);
    });

    it('replaces the earlier choice when toggled', () => {
      create({ selected: [ANA] });
      comp.toggle(BOB);
      expect(comp.chosenItems).toEqual([BOB]);
    });

    it('closes with null on cancel and on the close icon', () => {
      create();
      q<HTMLButtonElement>('.btn-cancel')!.click();
      q<HTMLButtonElement>('.lookup__x')!.click();
      expect(close.mock.calls).toEqual([[null], [null]]);
      expect(q('.btn-cancel')?.textContent?.trim()).toBe('Cancel');
    });
  });

  describe('multiple select', () => {
    it('starts with the already-chosen records ticked and as chips', () => {
      create({ multiple: true, selected: [ANA] });
      expect(comp.isChosen(ANA)).toBe(true);
      expect(all('.lookup__row')[0].classList).toContain('lookup__row--chosen');
      expect(all('.lookup__row')[0].querySelector('.lookup__tick')?.classList).toContain('lookup__tick--on');
      expect(q('.lookup__count')?.textContent).toBe('1 selected');
      expect(q('.lookup__chip')?.textContent).toContain('Ana Maria Lopez');
      expect(q('.lookup__chip-avatar')?.textContent).toBe('AL');
      expect(q('.lookup__confirm')?.textContent?.replace(/\s+/g, ' ').trim()).toBe('Select (1)');
    });

    it('toggles rows on click without closing, and confirms the selection', () => {
      create({ multiple: true });
      const confirm = () => q<HTMLButtonElement>('.lookup__confirm')!;
      expect(confirm().disabled).toBe(true);
      expect(confirm().textContent?.trim()).toBe('Select');

      all('.lookup__row')[0].click();
      all('.lookup__row')[1].click();
      fixture.detectChanges();
      expect(close).not.toHaveBeenCalled();
      expect(q('.lookup__count')?.textContent).toBe('2 selected');

      all('.lookup__row')[0].click();
      fixture.detectChanges();
      expect(comp.chosenItems).toEqual([BOB]);

      confirm().click();
      expect(close).toHaveBeenCalledWith([BOB]);
    });

    it('removes a chip and clears the whole selection', () => {
      create({ multiple: true, selected: [ANA, BOB, CY] });
      q<HTMLButtonElement>('.lookup__chip button')!.click();
      fixture.detectChanges();
      expect(comp.chosenItems).toEqual([BOB, CY]);
      expect(q('.lookup__link')?.textContent).toBe('Clear selection');
      q<HTMLButtonElement>('.lookup__link')!.click();
      fixture.detectChanges();
      expect(comp.chosen.size).toBe(0);
      expect(q('.lookup__chips')).toBeNull();
    });

    it('uses the configured confirm text and chip label', () => {
      create({ multiple: true, selected: [CY], confirmText: 'Add people', chipLabel: (u) => u.email ?? '' });
      expect(q('.lookup__confirm')?.textContent?.replace(/\s+/g, ' ').trim()).toBe('Add people (1)');
      expect(q('.lookup__chip')?.textContent).toContain('cy@x.io');
      expect(comp.initials(CY)).toBe('C');
    });
  });

  describe('cell helpers', () => {
    beforeEach(() => create());

    it('uses a column render function when given', () => {
      expect(comp.cell(ANA, { key: 'x', label: 'X', render: (u) => u.name.toUpperCase() })).toBe('ANA MARIA LOPEZ');
    });

    it('reads dot paths and turns missing values into empty text', () => {
      expect(comp.cell(ANA, { key: 'org.city', label: '' })).toBe('Pune');
      expect(comp.cell(BOB, { key: 'org.city', label: '' })).toBe('');
      expect(comp.cell(CY, { key: 'org.city', label: '' })).toBe('');
      expect(comp.cell(BOB, { key: 'email', label: '' })).toBe('');
    });

    it('falls back to "?" for a record with no label text', () => {
      expect(comp.initials({ id: 'z', name: '   ' })).toBe('?');
    });

    it('tracks rows by id', () => {
      expect(comp.trackRow(0, CY)).toBe('u3');
    });
  });

  it('uses the app texts from ROU_LOOKUP_TEXTS', () => {
    const texts: RouLookupTexts = {
      search: () => 'Chercher',
      typeToSearch: (n) => `Au moins ${n}`,
      noResults: () => 'Aucun',
      loadFailed: () => 'Échec',
      retry: () => 'Réessayer',
      selected: (n) => `${n} choisis`,
      clearSelection: () => 'Effacer',
      cancel: () => 'Annuler',
      select: () => 'Choisir',
    };
    fetch = vi.fn(() => of({ items: [], total: 0 }));
    create({ multiple: true, selected: [ANA] }, texts);
    expect(q<HTMLInputElement>('.lookup__search input')?.placeholder).toBe('Chercher');
    expect(q('.lookup__state p')?.textContent).toBe('Aucun');
    expect(q('.lookup__count')?.textContent).toBe('1 choisis');
    expect(q('.lookup__link')?.textContent).toBe('Effacer');
    expect(q('.btn-cancel')?.textContent?.trim()).toBe('Annuler');
    expect(q('.lookup__confirm')?.textContent).toContain('Choisir');

    fetch.mockReturnValue(throwError(() => ({})) as Observable<RouPickerPage<User>>);
    comp.retry();
    fixture.detectChanges();
    expect(q('.lookup__state--error p')?.textContent).toBe('Échec');
    expect(q('.lookup__retry')?.textContent?.trim()).toBe('Réessayer');
  });
});
