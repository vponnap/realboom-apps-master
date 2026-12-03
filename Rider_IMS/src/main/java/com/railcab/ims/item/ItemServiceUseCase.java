package com.railcab.ims.item;

import com.railcab.ims.common.PageResult;
import com.railcab.ims.enums.ImsEnums.HazmatClass;
import com.railcab.ims.enums.ImsEnums.ItemType;
import com.railcab.ims.enums.ImsEnums.TemperatureBand;
import com.railcab.ims.enums.ImsEnums.TrackingMode;

public interface ItemServiceUseCase {

    record CreateInput(String sku, String description, ItemType itemType, String baseUom, TrackingMode trackingMode,
                        boolean perishable, Integer shelfLifeDays, String categoryId, HazmatClass hazmatClass,
                        TemperatureBand temperatureBand, String actorId) {}
    record CreateOutput(Item item) {}
    CreateOutput create(CreateInput input);

    record UpdateInput(String id, String description, String baseUom, TrackingMode trackingMode, boolean perishable,
                        Integer shelfLifeDays, String categoryId, HazmatClass hazmatClass,
                        TemperatureBand temperatureBand, String actorId) {}
    record UpdateOutput(Item item) {}
    UpdateOutput update(UpdateInput input);

    record GetInput(String id) {}
    record GetOutput(Item item) {}
    GetOutput get(GetInput input);

    record SearchInput(String query, int page, int size) {}
    record SearchOutput(PageResult<Item> items) {}
    SearchOutput search(SearchInput input);

    record SubmitInput(String id, String actorId) {}
    record ApproveInput(String id, String actorId) {}
    record RejectInput(String id, String reason, String actorId) {}
    record RestrictInput(String id, String actorId) {}
    record DiscontinueInput(String id, String reason, boolean override, String actorId) {}
    record ReinstateInput(String id, String reason, String actorId) {}
    record ObsoleteInput(String id, String actorId) {}
    record TransitionOutput(Item item) {}

    TransitionOutput submit(SubmitInput input);
    TransitionOutput approve(ApproveInput input);
    TransitionOutput reject(RejectInput input);
    TransitionOutput restrict(RestrictInput input);
    TransitionOutput discontinue(DiscontinueInput input);
    TransitionOutput reinstate(ReinstateInput input);
    TransitionOutput obsolete(ObsoleteInput input);
}
