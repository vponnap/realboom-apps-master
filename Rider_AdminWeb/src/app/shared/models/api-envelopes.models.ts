/**
 * Response/request envelopes of the services reached through EnvelopeHttpService.
 *
 * - Rider_TrainService and Rider_ConfigService answer {@link CommonEnvelope} (`CommonResponseObject`)
 *   and expect writes wrapped as {@link WrappedRequest} (`{ requestObject: ... }`).
 * - Rider_WorkflowService answers {@link WorkflowEnvelope} (`ResponseObject`) and takes plain JSON bodies.
 */

/** Which envelope/convention a call uses. `train` and `config` are identical; they are separate for readability. */
export type EnvelopeKind = 'train' | 'config' | 'workflow';

/** `CommonResponseObject` of Rider_TrainService and Rider_ConfigService. */
export interface CommonEnvelope<T> {
  success: boolean;
  message?: string;
  responseObject?: T;
  errorCode?: string;
  timestamp?: string;
}

/** Former name used by the spec; same type. */
export type TrainEnvelope<T> = CommonEnvelope<T>;

/** `ResponseObject` of Rider_WorkflowService. */
export interface WorkflowEnvelope<T> {
  status: boolean;
  object?: T;
  errorMsg?: string;
}

/** `CommonRequestObject`: every Train/Config write body is wrapped in this. */
export interface WrappedRequest<T> {
  requestObject: T;
}

/** One Bean Validation failure (`FieldValidationError` record in the Train and Config services). */
export interface FieldError {
  field: string;
  message: string;
}

/** Normalised failure thrown by EnvelopeHttpService. */
export interface UnwrappedError {
  /** Server message when there is one, otherwise empty (use ApiErrorService for a user-facing text). */
  message: string;
  /** Machine-readable category (`VALIDATION_ERROR`, ...) when the service sent one. */
  errorCode?: string;
  /** HTTP status; 0 for a network failure, 200 for `success:false` answered with 200. */
  status: number;
  fieldErrors?: FieldError[];
}

/** One normalised page: always one-based `page`, whatever the service returns. */
export interface PageView<T> {
  items: T[];
  total: number;
  /** One-based. */
  page: number;
  pageSize: number;
  totalPages: number;
}

/** Result of a blob download. */
export interface BlobDownload {
  blob: Blob;
  /** From Content-Disposition when present. */
  filename: string | null;
}

/** Query-string values; `null`/`undefined`/empty strings are dropped. */
export type QueryParams = Record<string, string | number | boolean | null | undefined>;
