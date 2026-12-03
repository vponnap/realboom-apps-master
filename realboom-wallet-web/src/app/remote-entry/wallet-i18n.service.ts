import { Injectable, OnDestroy, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { Subscription } from 'rxjs';
import {
  WALLET_DEFAULT_LANGUAGE,
  WALLET_SUPPORTED_LANGUAGES,
  WALLET_TRANSLATION_LOADERS,
  WalletLanguage,
} from './wallet-remote.constants';

/**
 * Adds the portal's translations (namespaces `walletApp`, `walletNav`, `walletShared`, `walletAdminShared`,
 * `adminWallet`, `agentWallet`) to the host's TranslateService, which Rider_Web shares as a federation singleton.
 * The host owns the language switch; this only loads the matching bundle (and the English fallback) on demand.
 */
@Injectable({ providedIn: 'root' })
export class WalletI18nService implements OnDestroy {
  private readonly translate = inject(TranslateService);
  private readonly loaded = new Set<WalletLanguage>();
  private subscription?: Subscription;

  /** Idempotent: safe to call every time the portal opens. */
  async start(): Promise<void> {
    this.subscription ??= this.translate.onLangChange.subscribe((event) => {
      void this.ensureLoaded(event.lang);
    });
    await this.ensureLoaded(WALLET_DEFAULT_LANGUAGE);
    await this.ensureLoaded(this.translate.getCurrentLang());
  }

  ngOnDestroy(): void {
    this.subscription?.unsubscribe();
  }

  private async ensureLoaded(code: string | null | undefined): Promise<void> {
    const lang = this.resolve(code);
    if (this.loaded.has(lang)) return;
    try {
      const bundle = await WALLET_TRANSLATION_LOADERS[lang]();
      this.translate.setTranslation(lang, bundle.default, true);
      this.loaded.add(lang);
    } catch (err) {
      console.warn(`[WalletI18n] Could not load "${lang}" translations; keys fall back to English.`, err);
    }
  }

  private resolve(code: string | null | undefined): WalletLanguage {
    return (WALLET_SUPPORTED_LANGUAGES as readonly string[]).includes(code ?? '')
      ? (code as WalletLanguage)
      : WALLET_DEFAULT_LANGUAGE;
  }
}
