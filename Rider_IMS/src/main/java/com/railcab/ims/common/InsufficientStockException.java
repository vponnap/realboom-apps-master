package com.railcab.ims.common;

import java.math.BigDecimal;

import org.springframework.http.HttpStatus;

/** §9.4 409 insufficient-stock — BR-012: allocation/issue exceeded available quantity. */
public class InsufficientStockException extends ImsException {
    private final BigDecimal available;

    public InsufficientStockException(String message, BigDecimal available) {
        super(message);
        this.available = available;
    }

    public BigDecimal available() {
        return available;
    }

    @Override
    public HttpStatus status() {
        return HttpStatus.CONFLICT;
    }

    @Override
    public String type() {
        return "insufficient-stock";
    }
}
