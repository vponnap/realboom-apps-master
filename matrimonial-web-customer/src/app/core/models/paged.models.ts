/** One page of a list from matrimonial-api (Spring's Page, only the fields this app reads). */
export interface Paged<T> {
  content: T[];
  /** True on the last page. */
  last: boolean;
  totalElements: number;
}
