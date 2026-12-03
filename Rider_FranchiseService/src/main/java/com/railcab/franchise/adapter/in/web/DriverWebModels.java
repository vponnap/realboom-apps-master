package com.railcab.franchise.adapter.in.web;

import java.time.Instant;

import com.railcab.franchise.domain.FranchiseConstants;
import com.railcab.franchise.domain.driver.DriverMember;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Request and response shapes of the driver endpoints (internal and owner/administrator). */
public final class DriverWebModels {

    private DriverWebModels() {
    }

    /** A franchise a driver can pick, with its city. {@code name} is the code (a franchise has no name of its own). */
    public record FranchiseOptionResponse(String franchiseId, String code, String name, String cityId, String cityName) {
    }

    /** A franchise that takes drivers; {@code found} is false (other fields null) when it is not one. */
    public record DriverFranchiseLookupResponse(boolean found, String franchiseId, String code, String name, String ownerUserId) {
        static DriverFranchiseLookupResponse missing() {
            return new DriverFranchiseLookupResponse(false, null, null, null, null);
        }
    }

    /** A driver joining a franchise. The organization comes from the {@code X-Tenant-Id} header, never from the body. */
    @Schema(description = "A driver joining a franchise.")
    public record AddDriverRequest(
            @Schema(description = "The driver's login id (UAM).") @NotBlank @Size(max = 64) String userId,
            @Schema(description = "The franchise the driver rides for.") @NotBlank @Size(max = 64) String franchiseId,
            @Schema(description = "The driver's name.") @NotBlank @Size(max = FranchiseConstants.MAX_MEMBER_NAME_LENGTH) String name,
            @Schema(description = "The driver's phone, optional.") @Size(max = FranchiseConstants.MAX_MEMBER_PHONE_LENGTH) String phone,
            @Schema(description = "The driver's email, optional.") @Size(max = FranchiseConstants.MAX_MEMBER_EMAIL_LENGTH) String email) {
    }

    /** The driver's membership; {@code created} is false for an idempotent repeat. */
    /** An administrator links an existing driver to a franchise; the franchise is in the path and the organization comes from the token. */
    public record LinkDriverRequest(
            @Schema(description = "The driver's login id (UAM).") @NotBlank @Size(max = 64) String userId,
            @Schema(description = "The driver's name, optional (the user id when missing).") @Size(max = FranchiseConstants.MAX_MEMBER_NAME_LENGTH) String name,
            @Schema(description = "The driver's phone, optional.") @Size(max = FranchiseConstants.MAX_MEMBER_PHONE_LENGTH) String phone,
            @Schema(description = "The driver's email, optional.") @Size(max = FranchiseConstants.MAX_MEMBER_EMAIL_LENGTH) String email) {
    }

    public record AddDriverResponse(String memberId, String franchiseId, String userId, boolean created) {
    }

    /** The franchise a driver rides for; {@code found} is false (other fields null) for a company-run driver. */
    public record DriverFranchiseResponse(boolean found, String franchiseId, String code, String name, Instant memberSince) {
        static DriverFranchiseResponse missing() {
            return new DriverFranchiseResponse(false, null, null, null, null);
        }
    }

    /** One driver of a franchise in the owner's or administrator's list. */
    public record DriverRowResponse(String memberId, String userId, String name, String phone, String email, Instant onboardedAt) {
        static DriverRowResponse of(DriverMember driver) {
            return new DriverRowResponse(driver.memberId(), driver.userId(), driver.name(), driver.phone(), driver.email(),
                    driver.onboardedAt());
        }
    }
}
