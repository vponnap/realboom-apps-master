import { Component, ElementRef, HostListener, inject } from '@angular/core';
import { ROU_LANGUAGE_PROVIDER, RouLanguageProvider } from './rou-language-provider';
import { ROU_LANGUAGE_SWITCHER_DEFAULT_TEXTS, ROU_LANGUAGE_SWITCHER_TEXTS, RouLanguageSwitcherTexts } from './rou-language-switcher.texts';

/**
 * Self-contained language dropdown for screens outside an authenticated shell (login, register,
 * forgot-password): owns its own open/close state and outside-click handling. The languages, the
 * active one and the switch action come from the app through ROU_LANGUAGE_PROVIDER.
 */
@Component({
  selector: 'rou-language-switcher',
  standalone: false,
  templateUrl: './rou-language-switcher.html',
  styleUrl: './rou-language-switcher.scss',
})
export class RouLanguageSwitcher {
  readonly language: RouLanguageProvider = inject(ROU_LANGUAGE_PROVIDER);
  readonly texts: RouLanguageSwitcherTexts =
    inject(ROU_LANGUAGE_SWITCHER_TEXTS, { optional: true }) ?? ROU_LANGUAGE_SWITCHER_DEFAULT_TEXTS;
  private readonly elRef = inject<ElementRef<HTMLElement>>(ElementRef);

  menuOpen = false;

  toggleMenu(): void {
    this.menuOpen = !this.menuOpen;
  }

  selectLanguage(code: string): void {
    this.menuOpen = false;
    this.language.setLanguage(code);
  }

  @HostListener('document:click', ['$event'])
  onDocumentClick(event: Event): void {
    if (!this.elRef.nativeElement.contains(event.target as Node)) {
      this.menuOpen = false;
    }
  }
}
