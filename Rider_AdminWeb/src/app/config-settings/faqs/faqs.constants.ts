import {
  BANNER_ACTIVE_FILTERS,
  BANNER_AUDIENCES,
  BANNER_AUDIENCE_LABEL_KEYS,
  BANNER_LANGUAGES,
  BANNER_LANGUAGE_LABEL_KEYS,
  CONTENT_CITY_CODE_PATTERN,
  CONTENT_PAGE_SIZE_OPTIONS,
} from '../banners/banners.constants';
import { FaqFilter } from './faqs.models';

/** Limits mirror FaqDtos.FaqRequest in Rider_ConfigService. */
export const FAQ_QUESTION_MAX = 500;
export const FAQ_ANSWER_MAX = 20000;
export const FAQ_ORDER_MIN = 0;
export const FAQ_PAGE_SIZE = 20;
/** The server stores `en` when no language is sent. */
export const FAQ_DEFAULT_LANGUAGE = 'en';
/** Characters of the answer shown in the list. */
export const FAQ_ANSWER_PREVIEW = 120;

export const FAQ_AUDIENCES = BANNER_AUDIENCES;
export const FAQ_AUDIENCE_LABEL_KEYS = BANNER_AUDIENCE_LABEL_KEYS;
export const FAQ_LANGUAGES = BANNER_LANGUAGES;
export const FAQ_LANGUAGE_LABEL_KEYS = BANNER_LANGUAGE_LABEL_KEYS;
export const FAQ_ACTIVE_FILTERS = BANNER_ACTIVE_FILTERS;
export const FAQ_CITY_CODE_PATTERN = CONTENT_CITY_CODE_PATTERN;

export const EMPTY_FAQ_FILTER: FaqFilter = { q: '', audience: '', cityCode: '', language: '', active: null };

export const FAQ_PAGE_SIZE_OPTIONS = CONTENT_PAGE_SIZE_OPTIONS;

/** Columns of the FAQ list (`rou-common-table`); `answer` shows the shortened answer, `audience` adds city and language. */
export const FAQ_TABLE_COLUMNS: readonly { key: string; labelKey: string }[] = [
  { key: 'question', labelKey: 'adminConfigFaqs.question' },
  { key: 'answer', labelKey: 'adminConfigFaqs.answer' },
  { key: 'audience', labelKey: 'adminConfigContent.fields.audience' },
  { key: 'displayOrder', labelKey: 'adminConfigContent.order' },
  { key: 'active', labelKey: 'adminShared.fields.status' },
];
