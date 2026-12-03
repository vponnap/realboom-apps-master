package com.railcab.franchise.domain.packages;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.location.LocationType;
import com.railcab.franchise.domain.named.NamedPlanKind;
import com.railcab.franchise.domain.named.PlanLinks;

/**
 * A reusable franchise package of one organization: what a franchise gets for one application (the vertical) when it is opened from
 * it. It holds the named plans it follows: a fee plan, a commission plan and a referral plan, each picked by code (blank: the rules
 * that apply to the franchise anyway). The agent places a franchise starts with come from the fee plan, not from the package. A
 * franchise opened from a package is linked to those plans, so a new version of a named plan reaches it from the version's start date.
 *
 * @param name             unique within the organization, ignoring case
 * @param applicationCode  the application (vertical) the package is for, upper case
 * @param placeType        the type of place the package is for, or null for any place; a franchise opened from it must cover a place of
 *                         this type
 * @param plans            the named plans it picks
 * @param version          optimistic-lock counter; send it back when changing the package
 */
public record PackageTemplate(String id, String tenantId, String name, String applicationCode, String description, boolean active,
                              LocationType placeType, PlanLinks plans, long version) {

    /** A package for any place (no place type). */
    public PackageTemplate(String id, String tenantId, String name, String applicationCode, String description, boolean active,
                           PlanLinks plans, long version) {
        this(id, tenantId, name, applicationCode, description, active, null, plans, version);
    }

    public PackageTemplate {
        if (id == null || id.isBlank() || tenantId == null || tenantId.isBlank()) {
            throw FranchiseException.invalid("A package template needs an id and an organization");
        }
        if (name == null || name.isBlank()) {
            throw FranchiseException.invalid("The package name is required");
        }
        if (applicationCode == null || applicationCode.isBlank()) {
            throw FranchiseException.invalid("The application is required");
        }
        plans = plans == null ? PlanLinks.NONE : plans;
    }

    /** The code of the named plan of {@code kind} the package picks, or null. */
    public String planCode(NamedPlanKind kind) {
        return plans.code(kind);
    }

    /** The same template, switched on or off. */
    public PackageTemplate withActive(boolean newActive) {
        return new PackageTemplate(id, tenantId, name, applicationCode, description, newActive, placeType, plans, version);
    }
}
