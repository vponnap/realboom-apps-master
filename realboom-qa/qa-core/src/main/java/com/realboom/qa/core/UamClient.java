package com.realboom.qa.core;

import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;

import java.util.LinkedHashMap;
import java.util.Map;

/** Talks to UAM the way the apps do: every body is wrapped as {"requestObject": {...}}. */
public final class UamClient {
    private static final String AUTH = "/api/v1/uam/identity/auth";
    public static final String LOGIN_PATH = AUTH + "/login";
    public static final String REFRESH_PATH = AUTH + "/refresh";
    public static final String LOGOUT_PATH = AUTH + "/logout";
    public static final String PHONE_OTP_PATH = AUTH + "/phone/send-otp";
    public static final String ORGANIZATION_HEADER = "X-Organization-Code";
    public static final String USERS_PATH = "/api/v1/uam/users";
    public static final String ROLES_PATH = "/api/v1/uam/roles";
    public static final String ORGANIZATIONS_PATH = "/api/v1/uam/organizations";

    private final String baseUrl;

    public UamClient() {
        this(Config.require("uam.url"));
    }

    public UamClient(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public RequestSpecification request() {
        return RestAssured.given()
                .baseUri(baseUrl)
                .contentType(ContentType.JSON)
                .accept(ContentType.JSON)
                .filter(new EvidenceFilter());
    }

    public Response login(String username, String password) {
        Map<String, Object> credentials = new LinkedHashMap<>();
        credentials.put("username", username);
        credentials.put("password", password);
        return request().body(envelope(credentials)).post(LOGIN_PATH);
    }

    /** Signs in to a chosen organization (the {@code X-Organization-Code} header); a super admin may open any active one. */
    public Response loginToOrganization(String username, String password, String organizationCode) {
        Map<String, Object> credentials = new LinkedHashMap<>();
        credentials.put("username", username);
        credentials.put("password", password);
        return request().header(ORGANIZATION_HEADER, organizationCode).body(envelope(credentials)).post(LOGIN_PATH);
    }

    /** Second step of a sign-in for an account with an authenticator app: password plus the current code. */
    public Response loginWithTotp(String username, String password, String totpCode) {
        Map<String, Object> credentials = new LinkedHashMap<>();
        credentials.put("username", username);
        credentials.put("password", password);
        credentials.put("totpCode", totpCode);
        return request().body(envelope(credentials)).post(LOGIN_PATH);
    }

    /** A call to any UAM path with a bearer token and an optional {@code requestObject} body (null for none). */
    public Response call(String method, String path, String bearerToken, Object requestObject) {
        RequestSpecification spec = request();
        if (bearerToken != null) {
            spec = spec.header("Authorization", "Bearer " + bearerToken);
        }
        if (requestObject != null) {
            spec = spec.body(envelope(requestObject));
        }
        return spec.request(method, path);
    }

    /** A login call whose request object is empty, to check that the server rejects incomplete input. */
    public Response loginWithEmptyRequest() {
        return request().body(envelope(Map.of())).post(LOGIN_PATH);
    }

    public static Map<String, Object> envelope(Object requestObject) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("requestObject", requestObject);
        return body;
    }

    public Response refresh(String refreshToken) {
        return request().body(envelope(Map.of("refreshToken", refreshToken))).post(REFRESH_PATH);
    }

    /** Logout works without a token (it is then a no-op); with one it revokes that user's refresh tokens. */
    public Response logout(String accessToken) {
        RequestSpecification spec = request();
        if (accessToken != null) {
            spec = spec.header("Authorization", "Bearer " + accessToken);
        }
        return spec.body(envelope(Map.of())).post(LOGOUT_PATH);
    }

    public Response sendPhoneOtp(String phone) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("phone", phone);
        body.put("userType", "CUSTOMER");
        return request().body(envelope(body)).post(PHONE_OTP_PATH);
    }

    public static String refreshTokenOf(Response response) {
        return response.jsonPath().getString("responseObject.refreshToken");
    }

    /** The access token of a successful login response, or {@code null} when there is none. */
    public static String tokenOf(Response response) {
        String token = response.jsonPath().getString("responseObject.token");
        if (token == null) {
            token = response.jsonPath().getString("responseObject.accessToken");
        }
        return token;
    }
}
