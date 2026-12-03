import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { beforeEach, describe, expect, it } from 'vitest';
import { environment } from '../../../environments/environment';
import { ACCESS_TOKEN_STORAGE_KEY, USER_DATA_STORAGE_KEY } from '../constants/auth.constants';
import { LanguageService } from './language.service';

describe('LanguageService', () => {
  let http: HttpTestingController;

  function setup(signedIn: boolean): LanguageService {
    localStorage.clear();
    if (signedIn) {
      localStorage.setItem(ACCESS_TOKEN_STORAGE_KEY, 'at');
      localStorage.setItem(USER_DATA_STORAGE_KEY, JSON.stringify({ id: 'u1', role: 'CUSTOMER', mustChangePassword: false }));
    }
    TestBed.configureTestingModule({ imports: [TranslateModule.forRoot()], providers: [provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    return TestBed.inject(LanguageService);
  }

  beforeEach(() => TestBed.resetTestingModule());

  it('tells the API the language when a signed-in member changes it', () => {
    setup(true).setLanguage('ta');
    const req = http.expectOne(`${environment.matrimonyApiUrl}/account/language`);
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual({ preferredLanguage: 'TA' });
    req.flush(null);
  });

  it('sends nothing when signed out, or for a language the API has no code for', () => {
    setup(false).setLanguage('hi');
    http.expectNone(`${environment.matrimonyApiUrl}/account/language`);
    TestBed.resetTestingModule();
    setup(true).setLanguage('ar');
    http.expectNone(`${environment.matrimonyApiUrl}/account/language`);
  });
});
