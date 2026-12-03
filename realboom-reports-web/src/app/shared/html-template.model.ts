/**
 * Request and response shapes of the HTML report template endpoints of Rider_ReportService
 * (`/api/v1/reports/template-config/html/*`). Codes (template kind, paper size, orientation, warning and error codes)
 * are backend values and are never translated; the screens show translated labels through key maps.
 */

/** Kind of a report template: STYLE (styles for the built-in PDF/Excel layouts) or HTML (author-written page). */
export type TemplateKind = 'STYLE' | 'HTML';

/** The envelope every reports endpoint answers with. */
export interface ReportsApiEnvelope<T> {
  success: boolean;
  message?: string;
  responseObject: T;
  statusCode?: number;
}

/** One placeholder of the template data model, as the starter endpoint lists it (description is English API text). */
export interface HtmlTemplateVariable {
  name: string;
  /** `report` (anywhere) or the section it lives in (`rows`, `columns`, `parameters`, `customFields`, `cells`). */
  availableIn: string;
  /** `text`, `number`, `flag`, `list` or `map`. */
  type: string;
  description: string;
}

/** `GET /html/starter`: what the editor needs to help an author. */
export interface HtmlTemplateGuide {
  starterHtml: string;
  variables: HtmlTemplateVariable[];
  fontFamilies: string[];
  paperSizes: string[];
  orientations: string[];
  maxBodyBytes: number;
  maxRows: number;
  maxPreviewRows: number;
  maxPages: number;
  maxDataUriBytes: number;
}

/** A finding about a template: something removed by the sanitiser (`removal`) or a hint. */
export interface HtmlTemplateWarning {
  code: string;
  removal: boolean;
  message: string;
  detail?: string | null;
}

/** An item of `details.removed` of a 400 HTML_TEMPLATE_INVALID answer. */
export interface HtmlTemplateRemovedItem {
  code: string;
  message: string;
  detail?: string | null;
}

/** An item of `details.fieldErrors` of a 400 HTML_TEMPLATE_INVALID answer. */
export interface HtmlTemplateFieldError {
  field: string;
  message: string;
}

export interface HtmlPreviewColumn {
  key: string;
  label: string;
}

export interface HtmlPreviewParameter {
  name: string;
  operator: string;
  value: string;
}

export interface HtmlPreviewCustomField {
  name: string;
  label: string;
  dataType: string;
}

/** Sample data of a preview; without it the service fills in its built-in sample rows. */
export interface HtmlPreviewSampleData {
  reportName?: string;
  frequency?: string;
  fromDate?: string;
  toDate?: string;
  columns?: HtmlPreviewColumn[];
  rows?: Record<string, string | number | boolean | null>[];
  parameters?: HtmlPreviewParameter[];
  customFields?: HtmlPreviewCustomField[];
  amountKey?: string;
}

/** `POST /html/preview` request object (nothing is saved). */
export interface HtmlPreviewRequest {
  htmlBody: string;
  paperSize?: string;
  orientation?: string;
  productName?: string;
  templateName?: string;
  timeZone?: string;
  sampleData?: HtmlPreviewSampleData;
}

/** `POST /html/preview` response object. `saveable` false means create/update would refuse the template as it is. */
export interface HtmlPreviewResponse {
  contentType: string;
  fileName: string;
  pdfBase64: string;
  sizeBytes: number;
  pageCount: number;
  saveable: boolean;
  warnings: HtmlTemplateWarning[];
}

/** `POST /html/create` request object. */
export interface HtmlTemplateCreateRequest {
  productName: string;
  templateName: string;
  description: string;
  htmlBody: string;
  paperSize: string;
  orientation: string;
  renderTimeZone?: string;
}

/** `POST /html/update` request object: omitted fields keep their value; product, name and kind cannot change. */
export interface HtmlTemplateUpdateRequest {
  id: string;
  htmlBody?: string;
  paperSize?: string;
  orientation?: string;
  description?: string;
  renderTimeZone?: string;
  locale?: string;
  active?: boolean;
  changeReason?: string;
}

/** The template as `/inq`, create and update return it (HTML fields only; STYLE fields live on ReportTemplate). */
export interface HtmlTemplateRecord {
  id: string;
  templateName: string;
  productName: string;
  description?: string;
  templateKind: TemplateKind;
  reportFormat?: string;
  templateCode?: string;
  htmlBody?: string;
  htmlBodySha256?: string;
  htmlBodyBytes?: number;
  htmlWarnings?: string[];
  paperSize?: string;
  orientation?: string;
  renderTimeZone?: string;
  active?: boolean;
  version?: number;
}

/** `details` of an error answer (`responseObject` is the service's ApiError). */
export interface HtmlTemplateApiErrorDetails {
  fieldErrors?: HtmlTemplateFieldError[];
  removed?: HtmlTemplateRemovedItem[];
  limit?: string;
  allowed?: number;
}

/** `responseObject` of an error answer. */
export interface HtmlTemplateApiError {
  code?: string;
  message?: string;
  status?: number;
  details?: HtmlTemplateApiErrorDetails | null;
}
