import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { CONFIG_FAQS_URL } from '../../shared/constants/service-urls.constants';
import { PageView } from '../../shared/models/api-envelopes.models';
import { EnvelopeHttpService } from '../../shared/services/envelope-http.service';
import { FAQ_ANSWER_PREVIEW, FAQ_DEFAULT_LANGUAGE } from './faqs.constants';
import { FaqFilter, FaqFormValue, FaqRequest, FaqView } from './faqs.models';

function blankToUndefined(value: string | null | undefined): string | undefined {
  const text = (value ?? '').trim();
  return text === '' ? undefined : text;
}

/** Form values to the request body (blank optional text is omitted; the server defaults audience ALL, language en). */
export function toFaqRequest(form: FaqFormValue): FaqRequest {
  return {
    question: form.question.trim(),
    answer: form.answer.trim(),
    audience: blankToUndefined(form.audience)?.toUpperCase(),
    language: (blankToUndefined(form.language) ?? FAQ_DEFAULT_LANGUAGE).toLowerCase(),
    cityCode: blankToUndefined(form.cityCode)?.toUpperCase(),
    displayOrder: form.displayOrder ?? 0,
    active: form.active,
  };
}

/** Full-replace request rebuilt from a stored FAQ, with overrides. */
export function faqRequestFromView(view: FaqView, overrides: Partial<FaqRequest> = {}): FaqRequest {
  return {
    question: view.question,
    answer: view.answer,
    audience: view.audience,
    language: view.language,
    cityCode: view.cityCode ?? undefined,
    displayOrder: view.displayOrder,
    active: view.active,
    ...overrides,
  };
}

/** Single-line shortened answer for the list. */
export function shortAnswer(answer: string, max = FAQ_ANSWER_PREVIEW): string {
  const flat = answer.replace(/\s+/g, ' ').trim();
  return flat.length > max ? `${flat.slice(0, max)}…` : flat;
}

/** Rider_ConfigService FAQs (`/config/faqs`, privilege manage_content). */
@Injectable({ providedIn: 'root' })
export class ConfigFaqsService {
  private readonly api = inject(EnvelopeHttpService);

  list(page: number, pageSize: number, filter: FaqFilter): Observable<PageView<FaqView>> {
    return this.api.getPage<FaqView>('config', CONFIG_FAQS_URL, page, pageSize, {
      q: filter.q,
      audience: filter.audience,
      cityCode: filter.cityCode.toUpperCase(),
      language: filter.language,
      active: filter.active === null ? undefined : filter.active,
    });
  }

  create(form: FaqFormValue): Observable<FaqView> {
    return this.api.post<FaqView, FaqRequest>('config', CONFIG_FAQS_URL, toFaqRequest(form));
  }

  update(id: number, form: FaqFormValue): Observable<FaqView> {
    return this.api.put<FaqView, FaqRequest>('config', `${CONFIG_FAQS_URL}/${id}`, toFaqRequest(form));
  }

  setActive(view: FaqView, active: boolean): Observable<FaqView> {
    return this.api.put<FaqView, FaqRequest>('config', `${CONFIG_FAQS_URL}/${view.id}`, faqRequestFromView(view, { active }));
  }

  remove(id: number): Observable<void> {
    return this.api.delete<void>('config', `${CONFIG_FAQS_URL}/${id}`);
  }
}
