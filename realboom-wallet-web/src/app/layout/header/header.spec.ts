import { Component, NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { RouAppDialogService, RouThemeService } from 'rou-shared-lib';
import { Observable, of } from 'rxjs';
import { type Mock, vi } from 'vitest';
import { AuthService } from '../../core/services/auth.service';
import { Header } from './header';

@Component({ template: '', standalone: false })
class Blank {}

describe('Header', () => {
  let fixture: ComponentFixture<Header>;
  let auth: { user$: Observable<unknown>; logout: Mock };
  let dialog: { confirm: Mock };

  beforeEach(() => {
    auth = { user$: of({ id: 'u1', role: 'AGENT', name: 'Asha Agent', mustChangePassword: false }), logout: vi.fn() };
    dialog = { confirm: vi.fn() };
    TestBed.configureTestingModule({
      declarations: [Header, Blank],
      imports: [TranslateModule.forRoot()],
      providers: [
        provideRouter([{ path: 'admin/journals', component: Blank }]),
        { provide: AuthService, useValue: auth },
        { provide: RouAppDialogService, useValue: dialog },
        { provide: RouThemeService, useValue: { isDark: false, toggle: vi.fn() } },
      ],
      schemas: [NO_ERRORS_SCHEMA],
    });
    fixture = TestBed.createComponent(Header);
    fixture.detectChanges();
  });

  function root(): HTMLElement {
    return fixture.nativeElement as HTMLElement;
  }

  it('logs out at UAM only after the user confirms', () => {
    dialog.confirm.mockReturnValue(of(true));
    root().querySelector<HTMLButtonElement>('[data-testid="logout"]')!.click();
    expect(dialog.confirm).toHaveBeenCalledWith(
      expect.objectContaining({ title: 'walletApp.shell.logoutConfirm.title', variant: 'danger' }),
    );
    expect(auth.logout).toHaveBeenCalledTimes(1);
  });

  it('stays signed in when the confirmation is cancelled', () => {
    dialog.confirm.mockReturnValue(of(false));
    root().querySelector<HTMLButtonElement>('[data-testid="logout"]')!.click();
    expect(auth.logout).not.toHaveBeenCalled();
  });

  it('shows the user name and the title of the menu link matching the URL', async () => {
    expect(root().textContent).toContain('Asha Agent');
    await TestBed.inject(Router).navigateByUrl('/admin/journals');
    fixture.detectChanges();
    expect(root().querySelector('[data-testid="header-title"]')?.textContent?.trim()).toBe('walletApp.nav.items.adminJournals');
  });
});
