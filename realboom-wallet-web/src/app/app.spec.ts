import { DOCUMENT } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Title } from '@angular/platform-browser';
import { TranslateService } from '@ngx-translate/core';
import { vi } from 'vitest';
import { App } from './app';
import { APP_TITLE_KEY } from './core/constants/branding.constants';
import { TOAST_DISMISS_KEY } from './core/constants/shared-texts.constants';
import { BrandingService } from './core/services/branding.service';

describe('App', () => {
  const title = { setTitle: vi.fn() };
  const translate = { instant: vi.fn((key: string, params: { appName: string }) => `${key}|${params.appName}`) };

  function create(doc: Partial<Document>): App {
    TestBed.configureTestingModule({
      providers: [
        { provide: BrandingService, useValue: { branding: { appName: 'Acme', favicon: 'acme.png' } } },
        { provide: DOCUMENT, useValue: doc },
        { provide: Title, useValue: title },
        { provide: TranslateService, useValue: translate },
      ],
    });
    return TestBed.runInInjectionContext(() => new App());
  }

  afterEach(() => {
    title.setTitle.mockClear();
    TestBed.resetTestingModule();
  });

  it('titles the tab with the brand name and points the favicon at the brand icon', () => {
    const link = { href: '' };
    const app = create({ querySelector: vi.fn(() => link) as unknown as Document['querySelector'] });
    expect(title.setTitle).toHaveBeenCalledWith(`${APP_TITLE_KEY}|Acme`);
    expect(link.href).toBe('acme.png');
    expect(app.toastDismissKey).toBe(TOAST_DISMISS_KEY);
  });

  it('copes with a page that has no favicon link', () => {
    create({ querySelector: vi.fn(() => null) as unknown as Document['querySelector'] });
    expect(title.setTitle).toHaveBeenCalled();
  });
});
