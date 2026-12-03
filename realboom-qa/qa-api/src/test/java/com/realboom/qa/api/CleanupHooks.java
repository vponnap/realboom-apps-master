package com.realboom.qa.api;

import com.realboom.qa.core.UamClient;
import io.cucumber.java.After;

/** Removes the users, roles and organizations a scenario created, so QA data never piles up on the environment. */
public class CleanupHooks {
    private final World world;

    public CleanupHooks(World world) {
        this.world = world;
    }

    @After(order = 100)
    public void removeTestData() {
        if (world.adminToken == null) {
            return;
        }
        world.createdUserIds.forEach(id -> quietly(UamClient.USERS_PATH + "/" + id));
        world.createdRoleIds.forEach(id -> quietly(UamClient.ROLES_PATH + "/" + id));
        world.createdOrganizationIds.forEach(id -> quietly(UamClient.ORGANIZATIONS_PATH + "/" + id));
    }

    /** Clean-up must never hide the real test result, so a failed delete is ignored. */
    private void quietly(String path) {
        try {
            world.uam.call("DELETE", path, world.adminToken, null);
        } catch (RuntimeException ignored) {
            // Nothing to do: the next run uses fresh unique names anyway.
        }
    }
}
