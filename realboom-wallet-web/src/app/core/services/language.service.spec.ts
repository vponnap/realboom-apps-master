import { TestBed } from '@angular/core/testing';
import { TranslateLoader, TranslateModule } from '@ngx-translate/core';
import { of } from 'rxjs';
import { LANGUAGE_STORAGE_KEY } from '../constants/language.constants';
import { LanguageService } from './language.service';

class EmptyLoader implements TranslateLoader {
  getTranslation() {
    return of({});
  }
}

describe('LanguageService', () => {
  let service: LanguageService;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      imports: [TranslateModule.forRoot({ loader: { provide: TranslateLoader, useClass: EmptyLoader } })],
    });
    service = TestBed.inject(LanguageService);
  });

  afterEach(() => {
    localStorage.clear();
    document.documentElement.setAttribute('dir', 'ltr');
    document.documentElement.setAttribute('lang', 'en');
  });

  it('offers the seven languages', () => {
    expect(service.languages.map((l) => l.code)).toEqual(['en', 'hi', 'ta', 'te', 'kn', 'ml', 'ar']);
  });

  it('switches <html> to right-to-left for Arabic and back for Tamil, persisting the choice', () => {
    service.setLanguage('ar');
    expect(document.documentElement.getAttribute('dir')).toBe('rtl');
    expect(document.documentElement.getAttribute('lang')).toBe('ar');
    expect(service.current.code).toBe('ar');
    expect(localStorage.getItem(LANGUAGE_STORAGE_KEY)).toBe('ar');

    service.setLanguage('ta');
    expect(document.documentElement.getAttribute('dir')).toBe('ltr');
  });

  it('starts in the stored language and ignores unknown codes', async () => {
    localStorage.setItem(LANGUAGE_STORAGE_KEY, 'ar');
    await service.init();
    expect(service.currentLanguage).toBe('ar');
    expect(document.documentElement.getAttribute('dir')).toBe('rtl');

    service.setLanguage('xx');
    expect(service.currentLanguage).toBe('en');
  });
});
