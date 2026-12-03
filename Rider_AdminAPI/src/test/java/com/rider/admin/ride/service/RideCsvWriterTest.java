package com.rider.admin.ride.service;



import com.rider.admin.shared.money.Money;
import java.math.BigDecimal;
import com.rider.admin.ride.dto.BookingRideView;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RideCsvWriterTest {

    @Test
    void writesHeaderAndQuotesCommasAndQuotes() {
        BookingRideView ride = BookingRideView.builder().rideId("r1").status("cancelled").pickupLocation("A, Block \"B\"")
                .totalAmount(Money.of(new BigDecimal("120.5"), "INR")).cancellationFee(Money.of(new BigDecimal("0.0"), "INR")).build();
        String csv = RideCsvWriter.write(List.of(ride));
        String[] lines = csv.split("\r\n");
        assertThat(lines[0]).startsWith("rideId,status,createdAt");
        assertThat(lines[1]).isEqualTo("r1,cancelled,,,,,\"A, Block \"\"B\"\"\",,120.5,0.0,");
    }

    @Test
    void neutralisesSpreadsheetFormulas() {
        assertThat(RideCsvWriter.cell("=HYPERLINK(\"x\")")).isEqualTo("\"'=HYPERLINK(\"\"x\"\")\"");
        assertThat(RideCsvWriter.cell("+91 99999")).isEqualTo("'+91 99999");
        assertThat(RideCsvWriter.cell(-5.0)).isEqualTo("-5.0");
        assertThat(RideCsvWriter.cell(null)).isEmpty();
    }
}
