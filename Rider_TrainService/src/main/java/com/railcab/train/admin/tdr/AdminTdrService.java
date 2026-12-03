package com.railcab.train.admin.tdr;

import com.railcab.train.common.money.Amounts;
import com.railcab.train.admin.AdminConstants;
import com.railcab.train.admin.AdminPaging;
import com.railcab.train.admin.UserDirectory;
import com.railcab.train.admin.UserSummary;
import com.railcab.train.admin.booking.AdminBookingMapper;
import com.railcab.train.admin.booking.dto.TrainBookingItem;
import com.railcab.train.admin.refund.AdminRefundConstants;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.admin.tdr.dto.TdrFilingItem;
import com.railcab.train.cancellation.CancellationConstants;
import com.railcab.train.cancellation.persistence.TrainCancellation;
import com.railcab.train.cancellation.repository.TrainCancellationRepository;
import com.railcab.train.common.PageResult;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Implements {@link AdminTdrUseCase}. Filing a TDR with IRCTC belongs to the cancellation feature. */
@Service
public class AdminTdrService implements AdminTdrUseCase {

    private final TrainBookingRepository bookings;
    private final TrainCancellationRepository cancellations;
    private final AdminBookingMapper mapper;
    private final UserDirectory users;

    /**
     * @param bookings booking port
     * @param mapper   DTO mapper
     * @param users    user directory
     */
    public AdminTdrService(TrainBookingRepository bookings, TrainCancellationRepository cancellations,
                           AdminBookingMapper mapper, UserDirectory users) {
        this.bookings = bookings;
        this.cancellations = cancellations;
        this.mapper = mapper;
        this.users = users;
    }

    @Override
    public PageResult<TdrFilingItem> filings(String status, int page, int size) {
        PageResult<TrainCancellation> rows = cancellations.findTdrFilings(
                CancellationConstants.TDR_ID_PREFIX, AdminPaging.search(status), AdminPaging.page(page) - 1,
                AdminPaging.size(size, AdminConstants.DEFAULT_PAGE_SIZE));
        List<TdrFilingItem> items = rows.content().stream().map(AdminTdrService::toItem).toList();
        return new PageResult<>(items, rows.totalElements(), rows.totalPages(), rows.size(), rows.number(),
                items.size(), rows.first(), rows.last(), items.isEmpty());
    }

    private static TdrFilingItem toItem(TrainCancellation c) {
        return new TdrFilingItem(c.getId(), c.getBookingId(), c.getClientTxnId(), c.getAgentCanTxnId(),
                c.getTdrReasonIndex(), c.getCancelReason(), c.getTdrStatus(), Amounts.of(c.getRefundAmount(), c.getRefundAmountCurrency()),
                c.getCreatedBy(),
                c.getCreatedAt() == null ? null : c.getCreatedAt().toString(),
                c.getUpdatedAt() == null ? null : c.getUpdatedAt().toString());
    }

    @Override
    public List<TrainBookingItem> pending() {
        List<TrainBooking> rows = bookings.findTdrPending(AdminRefundConstants.LIST_LIMIT);
        List<String> ids = rows.stream().map(TrainBooking::getUserId).filter(Objects::nonNull).distinct().toList();
        Map<String, UserSummary> owners = ids.isEmpty() ? Map.of() : users.findAll(ids);
        return rows.stream().map(b -> mapper.toItem(b, owners.get(b.getUserId()))).toList();
    }
}
