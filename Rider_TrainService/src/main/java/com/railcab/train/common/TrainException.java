package com.railcab.train.common;

import org.springframework.http.HttpStatus;

public class TrainException extends RuntimeException {
    private final HttpStatus status;

    public TrainException(String message) {
        super(message);
        this.status = HttpStatus.BAD_REQUEST;
    }

    public TrainException(String message, HttpStatus status) {
        super(message);
        this.status = status;
    }

    public static TrainException notFound(String message) {
        return new TrainException(message, HttpStatus.NOT_FOUND);
    }

    public static TrainException conflict(String message) {
        return new TrainException(message, HttpStatus.CONFLICT);
    }

    public HttpStatus getStatus() {
        return status;
    }
}
