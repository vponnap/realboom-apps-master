import { Pipe, PipeTransform } from '@angular/core';
import { statusTone, StatusTone } from '../../shared/ui/ui.constants';
import { WALLET_LABEL_MAPS, WalletLabelKind } from './wallet.constants';

/** Translation key for an enum code, or the raw code when it has no key (shown untranslated). */
export function walletLabelKey(kind: WalletLabelKind, code: string | null | undefined): string {
  if (!code) return '';
  const map: Readonly<Record<string, string>> = WALLET_LABEL_MAPS[kind];
  return Object.hasOwn(map, code) ? map[code] : code;
}

/**
 * `{{ code | walletLabel: 'journalType' | translate }}`: maps an enum code to its translation key; codes without a
 * key pass through unchanged and the translate pipe then shows them as received.
 */
@Pipe({ name: 'walletLabel', standalone: false })
export class WalletLabelPipe implements PipeTransform {
  transform(code: string | null | undefined, kind: WalletLabelKind): string {
    return walletLabelKey(kind, code);
  }
}

/** `[tone]="code | walletTone: tones"`: status tone through a screen map, neutral for unknown codes. */
@Pipe({ name: 'walletTone', standalone: false })
export class WalletTonePipe implements PipeTransform {
  transform(code: string | null | undefined, tones: Readonly<Record<string, StatusTone>>): StatusTone {
    return statusTone(tones, code);
  }
}
