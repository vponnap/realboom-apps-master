import { BrandingConfig } from '../../core/models/branding.models';

/** One way to reach support: where it goes and how it is shown. */
export interface ContactChannel {
  key: 'email' | 'phone' | 'whatsapp';
  icon: string;
  labelKey: string;
  /** What is shown to the member. */
  text: string;
  /** What the link opens. */
  href: string;
}

/** Keeps only the digits (and a leading +) of a phone number, for tel: and wa.me links. */
export function dialable(value: string): string {
  const trimmed = value.trim();
  const digits = trimmed.replace(/\D/g, '');
  return trimmed.startsWith('+') ? `+${digits}` : digits;
}

/** The support channels that are configured in the branding JSON (a blank entry is left out). */
export function contactChannels(branding: Pick<BrandingConfig, 'supportEmail' | 'supportPhone' | 'supportWhatsapp'>): ContactChannel[] {
  const channels: ContactChannel[] = [];
  const email = branding.supportEmail?.trim();
  const phone = branding.supportPhone?.trim();
  const whatsapp = branding.supportWhatsapp?.trim();
  if (email) channels.push({ key: 'email', icon: 'bi-envelope', labelKey: 'customerApp.help.email', text: email, href: `mailto:${email}` });
  if (phone) channels.push({ key: 'phone', icon: 'bi-telephone', labelKey: 'customerApp.help.phone', text: phone, href: `tel:${dialable(phone)}` });
  if (whatsapp) {
    // wa.me wants the number in international format without + or spaces.
    channels.push({ key: 'whatsapp', icon: 'bi-whatsapp', labelKey: 'customerApp.help.whatsapp', text: whatsapp, href: `https://wa.me/${dialable(whatsapp).replace(/^\+/, '')}` });
  }
  return channels;
}
