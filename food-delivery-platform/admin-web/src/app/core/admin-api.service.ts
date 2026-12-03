import { Injectable } from "@angular/core";
import { HttpClient, HttpParams } from "@angular/common/http";
import { Observable } from "rxjs";
import { environment } from "./environment";
export interface PageResult<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}
/** Provided by the console's own routes (not in root), so its HttpClient is the one with the console's interceptors. */
@Injectable()
export class AdminApiService {
  private readonly root = `${environment.apiUrl}/admin`;
  constructor(private http: HttpClient) {}
  dashboard(): Observable<Record<string, unknown>> {
    return this.http.get<Record<string, unknown>>(`${this.root}/dashboard`);
  }
  list(
    resource: string,
    page = 0,
    size = 20,
    search = "",
    filters: Record<string, string> = {},
  ): Observable<PageResult<Record<string, unknown>>> {
    let params = new HttpParams()
      .set("page", page)
      .set("size", size)
      .set("search", search);
    Object.entries(filters).forEach(([key, value]) => {
      if (value) params = params.set(key, value);
    });
    return this.http.get<PageResult<Record<string, unknown>>>(
      `${this.root}/${resource}`,
      { params },
    );
  }
  get(resource: string, id: string) {
    return this.http.get<Record<string, unknown>>(
      `${this.root}/${resource}/${id}`,
    );
  }
  save(resource: string, value: Record<string, unknown>, id?: string) {
    return id
      ? this.http.put(`${this.root}/${resource}/${id}`, value)
      : this.http.post(`${this.root}/${resource}`, value);
  }
  delete(resource: string, id: string) {
    return this.http.delete(`${this.root}/${resource}/${id}`);
  }
  orderStatus(id: string, status: string) {
    return this.http.patch(`${this.root}/orders/${id}/status`, { status });
  }
  analytics(startDate?: string, endDate?: string) {
    let params = new HttpParams();
    if (startDate) params = params.set("startDate", startDate);
    if (endDate) params = params.set("endDate", endDate);
    return this.http.get<Record<string, unknown>>(`${this.root}/analytics`, {
      params,
    });
  }
  report(resource: string, filters: Record<string, string> = {}) {
    let params = new HttpParams();
    Object.entries(filters).forEach(([key, value]) => {
      if (value) params = params.set(key, value);
    });
    return this.http.get<Record<string, unknown>[]>(
      `${this.root}/reports/${resource}`,
      { params },
    );
  }
  exportReport(resource: string, filters: Record<string, string> = {}) {
    let params = new HttpParams();
    Object.entries(filters).forEach(([key, value]) => {
      if (value) params = params.set(key, value);
    });
    return this.http.get(`${this.root}/reports/${resource}/csv`, {
      params,
      responseType: "blob",
    });
  }
  refund(paymentId: string, amount?: number, reason = "Admin refund") {
    return this.http.post(`${this.root}/payments/${paymentId}/refund`, {
      amount,
      reason,
    });
  }
  assignDelivery(orderId: string, deliveryPartnerId: string) {
    return this.http.post(`${this.root}/orders/${orderId}/assign-delivery`, {
      deliveryPartnerId,
    });
  }
  updateStatus(resource: string, id: string, status: string) {
    return this.http.patch(`${this.root}/${resource}/${id}/status`, { status });
  }
  moderateReview(id: string, status: string) {
    return this.http.patch(`${this.root}/reviews/${id}/status`, { status });
  }
  replyTicket(
    id: string,
    value: { reply: string; status: string; priority: string },
  ) {
    return this.http.post(`${this.root}/support-tickets/${id}/reply`, value);
  }
  sendNotification(value: Record<string, unknown>) {
    return this.http.post(`${this.root}/notifications/send`, value);
  }
  upload(image: File) {
    const body = new FormData();
    body.append("image", image);
    return this.http.post<{ url: string }>(`${this.root}/uploads/images`, body);
  }
}
