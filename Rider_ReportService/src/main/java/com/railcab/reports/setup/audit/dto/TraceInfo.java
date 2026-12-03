package com.railcab.reports.setup.audit.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class TraceInfo {

    @JsonPropertyDescription("HTTP method used for the request.")
    private String method;

    @JsonPropertyDescription("Request URI that was invoked.")
    private String uri;

    @JsonPropertyDescription("HTTP response status code returned by the server.")
    private Integer status;

    @JsonPropertyDescription("Authenticated principal or service account that initiated the request.")
    private String principal;

    @JsonPropertyDescription("Time taken to process the request in seconds.")
    private Double timeTaken;

    @JsonPropertyDescription("HTTP request headers captured during request processing.")
    private Map<String, List<String>> requestHeaders;

    @JsonPropertyDescription("HTTP response headers returned by the server.")
    private Map<String, List<String>> responseHeaders;
}
