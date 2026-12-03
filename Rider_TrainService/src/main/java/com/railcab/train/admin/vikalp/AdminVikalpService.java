package com.railcab.train.admin.vikalp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.admin.AdminPaging;
import com.railcab.train.admin.vikalp.dto.VikalpAllotmentItem;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.repository.TrainBookingAdminFilter;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.common.PageResult;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Implements {@link AdminVikalpUseCase}. Opt-ins are already kept inside each booking's stored response, so this
 * reads bookings in the Vikalp-opted state and summarises their latest opt-in; nothing new is persisted. A booking
 * that was cancelled after opting leaves the list because its status changes.
 */
@Service
public class AdminVikalpService implements AdminVikalpUseCase {

    private final TrainBookingRepository bookings;
    private final ObjectMapper json;

    /**
     * @param bookings booking port
     * @param json     JSON reader for the stored booking response
     */
    public AdminVikalpService(TrainBookingRepository bookings, ObjectMapper json) {
        this.bookings = bookings;
        this.json = json;
    }

    @Override
    public PageResult<VikalpAllotmentItem> list(int page, int size) {
        TrainBookingAdminFilter filter = new TrainBookingAdminFilter(
                List.of(AdminVikalpConstants.STATUS_VIKALP_OPTED), null, null, null, null);
        PageResult<TrainBooking> rows = bookings.searchForAdmin(filter, AdminPaging.page(page) - 1,
                AdminPaging.size(size, AdminVikalpConstants.DEFAULT_PAGE_SIZE));
        List<VikalpAllotmentItem> items = rows.content().stream().map(this::toItem).toList();
        return new PageResult<>(items, rows.totalElements(), rows.totalPages(), rows.size(), rows.number(),
                items.size(), rows.first(), rows.last(), items.isEmpty());
    }

    private VikalpAllotmentItem toItem(TrainBooking b) {
        JsonNode selections = selectionsOf(b.getBookingResponse());
        JsonNode last = selections.isArray() && !selections.isEmpty() ? selections.get(selections.size() - 1) : null;
        int chosen = last != null && last.path("selectedTrainIndices").isArray() ? last.path("selectedTrainIndices").size() : 0;
        return new VikalpAllotmentItem(b.getId(), b.getClientTxnId(), b.getPnr(), b.getTrainName(),
                b.getJourneyDate() == null ? null : b.getJourneyDate().toString(),
                text(last, "opted_at"), chosen, text(last, "specialTrainFlag"),
                last == null ? null : text(last.path("response"), "statusMessage"),
                selections.isArray() ? selections.size() : 0);
    }

    private JsonNode selectionsOf(String bookingResponse) {
        if (bookingResponse == null || bookingResponse.isBlank()) {
            return json.nullNode();
        }
        try {
            return json.readTree(bookingResponse).path(AdminVikalpConstants.SELECTIONS_FIELD);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            return json.nullNode();
        }
    }

    private static String text(JsonNode node, String field) {
        if (node == null) {
            return null;
        }
        JsonNode v = node.path(field);
        return v.isMissingNode() || v.isNull() ? null : v.asText();
    }
}
