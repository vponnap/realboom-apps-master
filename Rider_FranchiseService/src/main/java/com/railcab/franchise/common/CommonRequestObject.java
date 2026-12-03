package com.railcab.franchise.common;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * The request envelope the franchise screens already send: the typed payload travels in {@code requestObject} and is
 * converted and validated by {@link CommonRequestMapper} against the endpoint's own request type. The other fields of the
 * platform envelope are accepted and ignored.
 */
@Data
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
@Schema(description = "Request envelope; the payload is requestObject.")
public class CommonRequestObject {
    @Schema(description = "Optional caller-supplied correlation id for this request.", example = "MSG-20260718-0001")
    private String messageID;
    @Schema(description = "The typed payload of the endpoint, converted and validated server-side.")
    private Object requestObject;
}
