package com.railcab.ims.location;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import com.railcab.ims.enums.ImsEnums.HazmatClass;
import com.railcab.ims.enums.ImsEnums.LocationLevel;
import com.railcab.ims.enums.ImsEnums.LocationType;
import com.railcab.ims.enums.ImsEnums.MixingRule;
import com.railcab.ims.enums.ImsEnums.TemperatureBand;

public interface LocationServiceUseCase {

    record CreateSiteInput(String code, String name, String legalEntityId, String timezone, String actorId) {}

    record CreateChildInput(String parentId, String code, String name, LocationLevel level, LocationType locationType,
                             Integer pickSequence, BigDecimal capacityWeight, BigDecimal capacityVolume,
                             MixingRule mixingRule, TemperatureBand temperatureBand, Set<HazmatClass> hazmatAllowed,
                             boolean pickable, boolean countable, String actorId) {}

    record CreateOutput(Location location) {}
    CreateOutput createSite(CreateSiteInput input);
    CreateOutput createChild(CreateChildInput input);

    record GetInput(String id) {}
    record GetOutput(Location location) {}
    GetOutput get(GetInput input);

    record ListBySiteInput(String siteId) {}
    record ListOutput(List<Location> locations) {}
    ListOutput listBySite(ListBySiteInput input);

    record ListSitesInput() {}
    ListOutput listSites(ListSitesInput input);

    enum StatusAction { BLOCK, UNBLOCK, START_MAINTENANCE, RETIRE }
    record ChangeStatusInput(String id, StatusAction action, String reason, String actorId) {}
    record ChangeStatusOutput(Location location) {}
    ChangeStatusOutput changeStatus(ChangeStatusInput input);
}
