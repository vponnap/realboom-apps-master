import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { NO_ERRORS_SCHEMA, Provider, Type } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { provideRouter, RouterModule, Routes } from '@angular/router';
import {
  ROU_APP_DIALOG_TEXTS,
  ROU_COMMON_TABLE_TEXTS,
  ROU_LANGUAGE_PROVIDER,
  ROU_LANGUAGE_SWITCHER_TEXTS,
  ROU_PHONE_NUMBER_INPUT_TEXTS,
  ROU_REFERENCE_FETCHER,
  ROU_SCREEN_HELP_TEXTS,
  ROU_SEARCHABLE_SELECT_TEXTS,
  ROU_TABLE_FOOTER_TEXTS,
  RouMaterialModule,
  RouSharedLibModule,
} from 'rou-shared-lib';
import { LanguageService } from '../core/services/language.service';
import {
  appDialogTexts,
  commonTableTexts,
  languageSwitcherTexts,
  phoneNumberInputTexts,
  searchableSelectTexts,
  tableFooterTexts,
} from '../core/rou-shared-lib-texts';
import { referenceFetcher } from '../core/reference-options.fetcher';
import { screenHelpTexts } from '../core/screen-help-texts';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import en from '../../assets/i18n/en.json';
import { SharedModule } from '../shared/shared-module';

/** Options of {@link createComponent}. */
export interface CreateComponentOptions {
  /** Extra components/directives to declare next to the one under test. */
  declarations?: Type<unknown>[];
  providers?: Provider[];
  /** Standalone components the template uses (for example the rou-shared-lib charts). */
  imports?: Type<unknown>[];
  routes?: Routes;
}

/**
 * Test-only helper: configures TestBed with the app's SharedModule (Material, rou-shared-lib, translate pipe, forms,
 * router), the real English translations and an HTTP testing backend, and creates the component. Unknown child
 * elements (other feature components) are ignored, so a screen is tested on its own.
 */
export function createComponent<T>(component: Type<T>, options: CreateComponentOptions = {}): ComponentFixture<T> {
  TestBed.configureTestingModule({
    declarations: [component, ...(options.declarations ?? [])],
    imports: [SharedModule, FormsModule, ReactiveFormsModule, RouterModule, RouMaterialModule, RouSharedLibModule, TranslateModule.forRoot(), ...(options.imports ?? [])],
    schemas: [NO_ERRORS_SCHEMA],
    providers: [
      provideHttpClient(),
      provideHttpClientTesting(),
      provideRouter(options.routes ?? []),
      { provide: ROU_APP_DIALOG_TEXTS, useFactory: appDialogTexts },
      { provide: ROU_COMMON_TABLE_TEXTS, useFactory: commonTableTexts },
      { provide: ROU_TABLE_FOOTER_TEXTS, useFactory: tableFooterTexts },
      { provide: ROU_PHONE_NUMBER_INPUT_TEXTS, useFactory: phoneNumberInputTexts },
      { provide: ROU_SEARCHABLE_SELECT_TEXTS, useFactory: searchableSelectTexts },
      { provide: ROU_REFERENCE_FETCHER, useFactory: referenceFetcher },
      { provide: ROU_SCREEN_HELP_TEXTS, useFactory: screenHelpTexts },
      { provide: ROU_LANGUAGE_SWITCHER_TEXTS, useFactory: languageSwitcherTexts },
      { provide: ROU_LANGUAGE_PROVIDER, useExisting: LanguageService },
      ...(options.providers ?? []),
    ],
  });
  const translate = TestBed.inject(TranslateService);
  translate.setTranslation('en', en as unknown as Parameters<TranslateService['setTranslation']>[1]);
  translate.use('en');
  const fixture = TestBed.createComponent(component);
  return fixture;
}

/**
 * Re-renders the component now. The test bed runs without zone.js, so plain field changes are not picked up by
 * `fixture.detectChanges()`; checking the component's own view is.
 */
export function refresh<T>(fixture: ComponentFixture<T>): void {
  fixture.componentRef.changeDetectorRef.detectChanges();
}

/** Renders, waits for async work, and renders again. */
export async function settle<T>(fixture: ComponentFixture<T>): Promise<void> {
  refresh(fixture);
  await fixture.whenStable();
  refresh(fixture);
}

/** The rendered root element of a fixture. */
export function host<T>(fixture: ComponentFixture<T>): HTMLElement {
  return fixture.nativeElement as HTMLElement;
}

/** The trimmed, whitespace-collapsed text of an element. */
export function textOf(element: Element | null | undefined): string {
  return (element?.textContent ?? '').replace(/\s+/g, ' ').trim();
}
