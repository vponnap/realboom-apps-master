import { InjectionToken } from '@angular/core';
import { RouAppSetting } from '../rou-app-setting';

/**
 * @deprecated Indian-only. Phone numbers of any country are accepted now (see rou-phone.util.ts); use `rouIsValidPhone`
 * or `rouPhoneValidator`. Kept so existing imports still compile.
 */
export const ROU_INDIAN_MOBILE_PATTERN = /^[6-9]\d{9}$/;

/** Longest phone number E.164 allows, calling code included. */
export const ROU_PHONE_MAX_E164_DIGITS = 15;

/** The country a number typed without a country code is read in, until the app provides ROU_PHONE_DEFAULT_COUNTRY. */
export const ROU_PHONE_FALLBACK_COUNTRY = 'IN';

/**
 * The country (ISO 3166 alpha-2, for example 'IN') the phone field starts on and reads a number written without a
 * country code in. An app provides it once, from its organization's home country; without it the platform default
 * (ROU_PHONE_FALLBACK_COUNTRY) is used.
 */
export const ROU_PHONE_DEFAULT_COUNTRY = new InjectionToken<RouAppSetting>('ROU_PHONE_DEFAULT_COUNTRY');
