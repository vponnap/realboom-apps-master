package com.railcab.train.admin.booking;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.admin.CsvWriter;
import com.railcab.train.admin.UserSummary;
import com.railcab.train.admin.booking.dto.TrainBookingItem;
import com.railcab.train.booking.persistence.TrainBooking;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AdminBookingMapperTest {

    private final AdminBookingMapper mapper = new AdminBookingMapper(new ObjectMapper());

    private static TrainBooking booking() {
        TrainBooking b = new TrainBooking();
        b.setId(7L);
        b.setUserId("user-1");
        b.setTrainNo("12951");
        b.setTrainName("Mumbai Rajdhani");
        b.setFromStn("NDLS");
        b.setToStn("BCT");
        b.setJClass("3A");
        b.setJQuota("GN");
        b.setIrctcBookingStatus("CNF");
        b.setLocalPaymentStatus("PAID");
        b.setContactMobile("9876543210");
        b.setTotalAmount(new BigDecimal("1000.00"));
        b.setPaidAmount(new BigDecimal("1100.00"));
        b.setPassengers("[{\"passengerName\":\"A\",\"passengerAge\":30,\"passengerCardNumber\":\"123412341234\"}]");
        return b;
    }

    @Test
    void exportRowMatchesTheHeadersAndCarriesNoPassengerIdentityData() {
        List<Object> row = mapper.toExportRow(booking(), new UserSummary("user-1", "=HYPERLINK(\"x\")", null, null));

        assertThat(row).hasSameSizeAs(AdminBookingConstants.EXPORT_HEADERS);
        assertThat(row.toString()).doesNotContain("123412341234");
        assertThat(row.get(11)).isEqualTo(1);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        CsvWriter.write(out, AdminBookingConstants.EXPORT_HEADERS, List.of(row));
        String csv = out.toString(StandardCharsets.UTF_8);
        assertThat(csv).contains("\"'=HYPERLINK(\"\"x\"\")\"");
        assertThat(csv).doesNotContain(",=HYPERLINK");
    }

    @Test
    void phoneFallsBackToTheBookingContactWhenTheDirectoryKnowsNobody() {
        TrainBookingItem item = mapper.toItem(booking(), null);

        assertThat(item.userName()).isEmpty();
        assertThat(item.userPhone()).isEqualTo("9876543210");
        assertThat(item.bookingStatus()).isEqualTo("Confirmed");
        assertThat(item.paymentStatus()).isEqualTo("Paid");
        assertThat(item.amount().value()).isEqualByComparingTo("1100.00");
        assertThat(item.refundEligible()).isFalse();
    }

    @Test
    void failedPaidBookingWithoutPnrIsOfferedForRefund() {
        TrainBooking b = booking();
        b.setIrctcBookingStatus("FAILED");
        b.setRazorpayPaymentId("pay_1");
        b.setRefundStatus("NONE");

        assertThat(mapper.toItem(b, null).refundEligible()).isTrue();
        b.setRefundStatus("PROCESSING");
        assertThat(mapper.toItem(b, null).refundEligible()).isFalse();
    }
}
