/** FAQ as returned by Rider_ConfigService (FaqDtos.FaqView). */
export interface FaqView {
  id: number;
  question: string;
  answer: string;
  audience: string;
  language: string;
  cityCode: string | null;
  displayOrder: number;
  active: boolean;
  createdBy: string | null;
  updatedBy: string | null;
  createdAt: string;
  updatedAt: string;
}

/** Body of `POST /config/faqs` and `PUT /config/faqs/{id}` (update replaces every field). */
export interface FaqRequest {
  question: string;
  answer: string;
  audience?: string;
  language?: string;
  cityCode?: string;
  displayOrder?: number;
  active?: boolean;
}

export interface FaqFilter {
  q: string;
  audience: string;
  cityCode: string;
  language: string;
  active: boolean | null;
}

export interface FaqFormValue {
  question: string;
  answer: string;
  audience: string;
  language: string;
  cityCode: string;
  displayOrder: number | null;
  active: boolean;
}
