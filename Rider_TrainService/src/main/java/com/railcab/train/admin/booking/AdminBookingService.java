package com.railcab.train.admin.booking;

import com.railcab.train.admin.AdminPaging;
import com.railcab.train.admin.UserDirectory;
import com.railcab.train.admin.UserSummary;
import com.railcab.train.admin.booking.dto.TrainBookingItem;
import com.railcab.train.admin.booking.dto.TrainBookingListResponse;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.repository.TrainBookingAdminFilter;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.booking.repository.TrainBookingStatusCountRow;
import com.railcab.train.common.PageResult;
import com.railcab.train.common.TrainException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** Implements {@link AdminBookingUseCase} over the booking port and the user directory. */
@Service
public class AdminBookingService implements AdminBookingUseCase {

    private final TrainBookingRepository bookings;
    private final AdminBookingMapper mapper;
    private final UserDirectory users;

    /**
     * @param bookings booking port
     * @param mapper   DTO mapper
     * @param users    user directory used to add names and phones
     */
    public AdminBookingService(TrainBookingRepository bookings, AdminBookingMapper mapper, UserDirectory users) {
        this.bookings = bookings;
        this.mapper = mapper;
        this.users = users;
    }

    @Override
    public TrainBookingListResponse list(ListInput input) {
        int page = AdminPaging.page(input.page());
        int size = AdminPaging.size(input.pageSize(), AdminBookingConstants.DEFAULT_PAGE_SIZE);
        TrainBookingAdminFilter filter = filter(input.status(), input.query(), input.fromDate(), input.toDate(),
                input.travelClass(), input.paymentStatus());

        PageResult<TrainBooking> result = bookings.searchForAdmin(filter, page - 1, size);
        Map<String, UserSummary> owners = owners(result.content());
        List<TrainBookingItem> items = result.content().stream()
                .map(b -> mapper.toItem(b, owners.get(b.getUserId()))).toList();

        long all = 0;
        long confirmed = 0;
        long pending = 0;
        long failed = 0;
        long cancelled = 0;
        for (TrainBookingStatusCountRow row : bookings.countByIrctcBookingStatus()) {
            all += row.count();
            switch (mapper.mapBookingStatus(row.irctcBookingStatus())) {
                case AdminBookingConstants.LABEL_CONFIRMED -> confirmed += row.count();
                case AdminBookingConstants.LABEL_CANCELLED -> cancelled += row.count();
                case AdminBookingConstants.LABEL_FAILED -> failed += row.count();
                default -> pending += row.count();
            }
        }
        return new TrainBookingListResponse(items, result.totalElements(), page, size,
                new TrainBookingListResponse.StatusCounts(all, confirmed, pending, failed, cancelled));
    }

    @Override
    public ExportOutput export(ExportInput input) {
        TrainBookingAdminFilter filter = filter(input.status(), input.query(), input.fromDate(), input.toDate(),
                input.travelClass(), input.paymentStatus());
        List<TrainBooking> rows = bookings.findAllForAdmin(filter, AdminBookingConstants.EXPORT_ROW_CAP);
        Map<String, UserSummary> owners = owners(rows);
        List<List<Object>> table = rows.stream().map(b -> mapper.toExportRow(b, owners.get(b.getUserId()))).toList();
        return new ExportOutput(AdminBookingConstants.EXPORT_HEADERS, table);
    }

    @Override
    public TrainBookingItem detail(Long id) {
        TrainBooking booking = bookings.findById(id).orElseThrow(() -> TrainException.notFound("Booking not found"));
        return mapper.toItem(booking, users.find(booking.getUserId()).orElse(null));
    }

    /**
     * Turns the tab name into a repository filter ("Pending" means "not one of the known statuses").
     *
     * @param status   tab name
     * @param query    free text
     * @param fromDate earliest journey date
     * @param toDate   latest journey date
     * @param travelClass   journey class code, or blank / All
     * @param paymentStatus Paid, Failed, Refunded, Pending, or blank / All
     * @return the filter
     */
    TrainBookingAdminFilter filter(String status, String query, String fromDate, String toDate, String travelClass,
                                   String paymentStatus) {
        List<String> include = null;
        List<String> exclude = null;
        switch (status == null ? "All" : status) {
            case AdminBookingConstants.LABEL_CONFIRMED -> include = AdminBookingConstants.CONFIRMED_STATUSES;
            case AdminBookingConstants.LABEL_CANCELLED -> include = AdminBookingConstants.CANCELLED_STATUSES;
            case AdminBookingConstants.LABEL_FAILED -> include = AdminBookingConstants.FAILED_STATUSES;
            case AdminBookingConstants.LABEL_PENDING -> exclude = AdminBookingConstants.ALL_KNOWN_STATUSES;
            default -> {
                // "All": no restriction
            }
        }
        List<String> paymentInclude = null;
        List<String> paymentExclude = null;
        String payment = paymentStatus == null ? "" : paymentStatus.trim();
        if (payment.equalsIgnoreCase(AdminBookingConstants.PAYMENT_PAID)) {
            paymentInclude = List.of("PAID");
        } else if (payment.equalsIgnoreCase(AdminBookingConstants.PAYMENT_FAILED)) {
            paymentInclude = List.of("FAILED");
        } else if (payment.equalsIgnoreCase(AdminBookingConstants.PAYMENT_REFUNDED)) {
            paymentInclude = List.of("REFUNDED");
        } else if (payment.equalsIgnoreCase(AdminBookingConstants.PAYMENT_PENDING)) {
            // "Pending" is everything that is not paid, failed or refunded (see AdminBookingMapper).
            paymentExclude = AdminBookingConstants.KNOWN_PAYMENT_STATUSES;
        } else if (!payment.isEmpty() && !payment.equalsIgnoreCase(AdminBookingConstants.FILTER_ALL)) {
            throw new TrainException("paymentStatus must be one of All, Paid, Failed, Refunded or Pending");
        }
        String cls = travelClass == null ? "" : travelClass.trim();
        if (cls.equalsIgnoreCase(AdminBookingConstants.FILTER_ALL)) {
            cls = "";
        }
        return new TrainBookingAdminFilter(include, exclude, date(fromDate, "fromDate"), date(toDate, "toDate"),
                AdminPaging.search(query), cls.isEmpty() ? null : cls, paymentInclude, paymentExclude);
    }

    private Map<String, UserSummary> owners(Collection<TrainBooking> rows) {
        List<String> ids = rows.stream().map(TrainBooking::getUserId).filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return users.findAll(ids).entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a));
    }

    private static LocalDate date(String raw, String name) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException e) {
            throw new TrainException(name + " must be a date in yyyy-MM-dd format");
        }
    }
}
