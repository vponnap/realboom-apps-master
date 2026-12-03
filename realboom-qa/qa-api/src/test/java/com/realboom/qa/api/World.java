package com.realboom.qa.api;

import com.realboom.qa.core.UamClient;
import io.restassured.response.Response;

import java.util.ArrayList;
import java.util.List;

/** State shared by the steps of one scenario (PicoContainer creates a fresh one per scenario). */
public class World {
    public final UamClient uam = new UamClient();
    public Response response;
    public String accessToken;
    public String refreshToken;
    public String usedRefreshToken;

    /** The QA admin's token, kept when a scenario signs in as someone else, so the test data can be cleaned up. */
    public String adminToken;

    /** The user and role the scenario last created, and the login details of that user. */
    public String userId;
    public String username;
    public String roleId;
    public String roleCode;
    public String organizationId;
    public String organizationCode;

    /** Everything created by the scenario, deleted again by {@link CleanupHooks} (newest first). */
    public final List<String> createdUserIds = new ArrayList<>();
    public final List<String> createdRoleIds = new ArrayList<>();
    public final List<String> createdOrganizationIds = new ArrayList<>();

    public void remember(Response signIn) {
        response = signIn;
        accessToken = UamClient.tokenOf(signIn);
        refreshToken = UamClient.refreshTokenOf(signIn);
    }
}
