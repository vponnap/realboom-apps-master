package com.rider.admin.shared.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ResponseObject {

    private boolean status;
    private Object data;
    private String message;
    private String errorCode;
    private LocalDateTime timestamp = LocalDateTime.now();

    public static ResponseObject success(Object data) {
        ResponseObject r = new ResponseObject();
        r.setStatus(true);
        r.setData(data);
        return r;
    }

    public static ResponseObject success(Object data, String message) {
        ResponseObject r = success(data);
        r.setMessage(message);
        return r;
    }

    public static ResponseObject error(String message) {
        ResponseObject r = new ResponseObject();
        r.setStatus(false);
        r.setMessage(message);
        return r;
    }

    public static ResponseObject error(String message, String errorCode) {
        ResponseObject r = error(message);
        r.setErrorCode(errorCode);
        return r;
    }
}
