import { Injectable } from '@angular/core';
import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { RouAmount, rouAmountValue } from 'rou-shared-lib';
import { environment } from '../../../environments/environment';

export interface PaymentDashboardSummary {
  totalTransactions: number;
  successCount: number;
  failedCount: number;
  pendingCount: number;
  /** Money is { code, value } (money stage 3). */
  totalAmount: RouAmount | null;
  successAmount: RouAmount | null;
  refundedAmount: RouAmount | null;
  successRate: number;
}

export interface PaymentTransaction {
  id: string;
  gateway: string;
  invoiceNumber: string;
  paymentId: string;
  transactionId: string;
  rrn: string;
  authCode: string;
  actionCode: string;
  /** The payment amount { code, value }; the currency is inside (the separate transactionCurrency is gone). */
  transactionAmount: RouAmount | null;
  status: string;
  paymentMode: string;
  cardType: string;
  customerName: string;
  mobile: string;
  email: string;
  customerVpa: string;
  merchantName: string;
  createdAt: string;
  updatedAt: string;
  saleDateTime: string;
  errorMessage: string;
  refundId: string;
  refundAmount: RouAmount | null;
  refundStatus: string;
  refundReason: string;
  refundedAt: string;
  settlementStatus: string;
  settlementReference: string;
  settlementRemarks: string;
  settledAt: string;
  userId: string;
  distributeId: string;
  applicationId: string;
  // Rider_PaymentService extras (via AdminAPI /payment)
  receiptNumber?: string;
  providerOrderId?: string;
  rideId?: string;
  driverId?: string;
}

/** One step in a payment's lifecycle (GET /transitions/{paymentId}), oldest first. */
export interface PaymentStateTransition {
  stageName?: string;
  fromState?: string;
  toState?: string;
  /** What drove the change: CHECKOUT, STATUS_POLL, RECONCILE, SETTLEMENT, REFUND, PAYMENT_SERVICE or DERIVED. */
  source?: string;
  reason?: string;
  transitionedAt?: string;
}

export interface PaymentPage {
  content: PaymentTransaction[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

export interface PaymentSessionResult {
  gateway: string;
  paymentId: string;
  orderId: string;
  transactionId: string;
  status: string;
  checkoutConfig: Record<string, any>;
  checkoutUrl: string;
}

export interface PaymentFilters {
  page?: number;
  size?: number;
  status?: string;
  gateway?: string;
  userId?: string;
  fromDate?: string;
  toDate?: string;
}

@Injectable({ providedIn: 'root' })
export class PaymentService {
  private base = environment.paymentApiUrl;

  constructor(private http: HttpClient) {}

  private jsonHeaders(): HttpHeaders {
    return new HttpHeaders({ 'Content-Type': 'application/json' });
  }

  private unwrap<T>(r: any): T {
    // AdminAPI wraps in { status, data }; the older payment gateway used { object }.
    return (r?.data ?? r?.object ?? r) as T;
  }

  getDashboardSummary(): Observable<PaymentDashboardSummary> {
    return this.http.get<any>(`${this.base}/dashboard/summary`)
      .pipe(map(r => this.unwrap<PaymentDashboardSummary>(r)));
  }

  getTransactions(filters: PaymentFilters = {}): Observable<PaymentPage> {
    const body: Record<string, any> = {
      page: filters.page ?? 0,
      size: filters.size ?? 20,
    };
    if (filters.status) body['status'] = filters.status;
    if (filters.gateway) body['gateway'] = filters.gateway;
    if (filters.userId) body['userId'] = filters.userId;
    if (filters.fromDate) body['fromDate'] = filters.fromDate;
    if (filters.toDate) body['toDate'] = filters.toDate;

    return this.http.post<any>(`${this.base}/getall`, body, { headers: this.jsonHeaders() })
      .pipe(map(r => this.unwrap<PaymentPage>(r)));
  }

  getTransaction(id: string): Observable<PaymentTransaction> {
    return this.http.get<any>(`${this.base}/inq`, { params: new HttpParams().set('id', id) })
      .pipe(map(r => this.unwrap<PaymentTransaction>(r)));
  }

  getStateTransitions(paymentId: string): Observable<PaymentStateTransition[]> {
    return this.http.get<any>(`${this.base}/transitions/${encodeURIComponent(paymentId)}`)
      .pipe(map(r => this.unwrap<PaymentStateTransition[]>(r) ?? []));
  }

  /**
   * Asks the payment gateway for the payment's live status and applies it (a payment whose
   * webhook never arrived stays INITIATED until something checks). Returns the updated payment.
   */
  checkStatus(paymentId: string): Observable<PaymentTransaction> {
    return this.http.post<any>(`${this.base}/check-status`, { paymentId }, { headers: this.jsonHeaders() })
      .pipe(map(r => this.unwrap<PaymentTransaction>(r)));
  }

  /** A refund; no amount (or one that is not above zero) refunds the whole payment. The amount travels as { code, value }. */
  refund(transactionId: string, amount?: RouAmount | null, reason = 'Admin refund'): Observable<PaymentTransaction> {
    const body: Record<string, any> = { transactionId, reason };
    if (amount && (rouAmountValue(amount) ?? 0) > 0) body['amount'] = amount;
    return this.http.post<any>(`${this.base}/refund`, body, { headers: this.jsonHeaders() })
      .pipe(map(r => this.unwrap<PaymentTransaction>(r)));
  }

  settle(transactionId: string, settlementReference: string, remarks = ''): Observable<PaymentTransaction> {
    return this.http.post<any>(
      `${this.base}/settlement`,
      { transactionId, settlementReference, remarks },
      { headers: this.jsonHeaders() },
    ).pipe(map(r => this.unwrap<PaymentTransaction>(r)));
  }

  createPayment(request: {
    customerName: string;
    customerMobileNo: string;
    customerEmailId: string;
    /** { code, value }: the currency is inside the amount (no separate currency field). */
    amount: RouAmount;
    orderId: string;
    userId?: string;
    gateway?: string;
  }): Observable<PaymentSessionResult> {
    const body = {
      gateway: 'RAZORPAY',
      applicationId: 'rider_ADMIN',
      ...request,
    };
    return this.http.post<any>(`${this.base}/create-payment`, body, { headers: this.jsonHeaders() })
      .pipe(map(r => this.unwrap<PaymentSessionResult>(r)));
  }
}
