import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { RouterModule, provideRouter } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { ROU_PRIVILEGES_CHANGED_EVENT } from 'rou-shared-lib';
import { of } from 'rxjs';
import { vi } from 'vitest';
import { AuthService } from '../../core/services/auth.service';
import { PrivilegeService } from '../../core/services/privilege.service';
import { Sidebar } from './sidebar';

describe('Sidebar', () => {
  let fixture: ComponentFixture<Sidebar>;
  let granted: Set<string>;

  beforeEach(() => {
    granted = new Set<string>();
    TestBed.configureTestingModule({
      declarations: [Sidebar],
      imports: [RouterModule, TranslateModule.forRoot()],
      providers: [
        provideRouter([]),
        { provide: PrivilegeService, useValue: { canAccess: vi.fn((key: string) => granted.has(key)) } },
        { provide: AuthService, useValue: { user$: of(null) } },
      ],
      schemas: [NO_ERRORS_SCHEMA],
    });
  });

  function render(): HTMLElement {
    fixture = TestBed.createComponent(Sidebar);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  function links(root: HTMLElement): string[] {
    return Array.from(root.querySelectorAll('a.nav-item')).map((a) => a.getAttribute('href') ?? '');
  }

  it('shows only the links the user may open, and hides a section with none', () => {
    granted = new Set(['view_agent_wallet', 'view_agent_earnings']);
    const root = render();
    expect(links(root)).toEqual(['/agent', '/agent/earnings']);
    expect(root.querySelector('[data-section="access"]')).not.toBeNull();
    expect(root.querySelector('[data-section="operations"]')).toBeNull();
    expect(root.querySelectorAll('.nav-section-label').length).toBe(1);
  });

  it('shows the steps in order (access, configuration, daily operations); system accounts follows the overview key', () => {
    granted = new Set(['load_agent_wallet', 'view_wallet_overview']);
    const root = render();
    expect(links(root)).toEqual(['/agent/load', '/admin/system-accounts', '/admin']);
    expect(root.querySelectorAll('.nav-section-label').length).toBe(3);
  });

  it('renders no section at all when nothing is allowed', () => {
    const root = render();
    expect(root.querySelectorAll('.nav-section').length).toBe(0);
  });

  it('re-checks visibility when the privileges change', () => {
    const root = render();
    expect(links(root)).toEqual([]);
    granted.add('view_wallet_journals');
    window.dispatchEvent(new Event(ROU_PRIVILEGES_CHANGED_EVENT));
    fixture.detectChanges();
    expect(links(root)).toEqual(['/admin/journals']);
  });

  it('hides the labels in the collapsed rail but keeps accessible names', () => {
    granted = new Set(['view_agent_wallet']);
    fixture = TestBed.createComponent(Sidebar);
    fixture.componentRef.setInput('collapsed', true);
    fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;
    expect(root.querySelector('.nav-label')).toBeNull();
    expect(root.querySelector('a.nav-item')?.getAttribute('aria-label')).toBe('walletApp.nav.items.agentWallet');
  });
});
