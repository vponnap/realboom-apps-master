package com.railcab.franchise.domain.subscription;

/** The cashback of a charge: due the next day (PENDING), credited, or none (a 0% plan or a failed charge). */
public enum CashbackStatus {
    PENDING, CREDITED, NONE
}
