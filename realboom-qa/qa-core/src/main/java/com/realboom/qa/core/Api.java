package com.realboom.qa.core;

import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;

/** Plain HTTP calls to any service by its short name (uam, dms, nms, gateway): the address comes from the environment file. */
public final class Api {
    private Api() {
    }

    public static RequestSpecification to(String service) {
        return RestAssured.given()
                .baseUri(Config.require(service + ".url"))
                .contentType(ContentType.JSON)
                .accept(ContentType.JSON)
                .filter(new EvidenceFilter());
    }

    public static Response get(String service, String path, String bearerToken) {
        RequestSpecification spec = to(service);
        if (bearerToken != null) {
            spec = spec.header("Authorization", "Bearer " + bearerToken);
        }
        return spec.get(path);
    }

    /** Multipart file upload with extra form fields (for DMS and similar). The file bytes are not attached to the report. */
    public static Response upload(String service, String path, String bearerToken, String fileName,
                                  String contentType, byte[] content, java.util.Map<String, String> fields) {
        RequestSpecification spec = RestAssured.given()
                .baseUri(Config.require(service + ".url"))
                .accept(ContentType.JSON)
                .filter(new EvidenceFilter())
                .multiPart("file", fileName, content, contentType);
        for (var field : fields.entrySet()) {
            spec = spec.multiPart(field.getKey(), field.getValue());
        }
        if (bearerToken != null) {
            spec = spec.header("Authorization", "Bearer " + bearerToken);
        }
        return spec.post(path);
    }
}
