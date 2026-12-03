package com.railcab.train.booking;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.booking.TrainFareCalculator.FareQuote;
import com.railcab.train.commission.persistence.TrainClassCommission;
import com.railcab.train.commission.repository.TrainClassCommissionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TrainFareCalculatorTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private TrainClassCommissionRepository commissions;
    private TrainFareCalculator calculator;

    @BeforeEach
    void setUp() {
        commissions = mock(TrainClassCommissionRepository.class);
        when(commissions.findByClassCode(anyString())).thenReturn(Optional.empty());
        calculator = new TrainFareCalculator(commissions, new BigDecimal("2.0"), new BigDecimal("18"),
                new BigDecimal("20"), new BigDecimal("10"));
    }

    private static JsonNode irctc(String json) throws Exception {
        return MAPPER.readTree(json);
    }

    private static final String BASIC = """
            {"fare":"1011.8","baseFare":"900","totalFare":"1000","wpServiceCharge":"10","wpServiceTax":"1.8",
             "totalCollectibleAmount":"1011.80","cateringCharge":"0"}""";

    @Test
    void defaultFlatAgentChargeAndPaymentFeeWhenClassHasNoCommissionRow() throws Exception {
        FareQuote q = calculator.quote(irctc(BASIC), "sl", false, 1);

        assertThat(q.totalFare()).isEqualByComparingTo("1000.00");
        assertThat(q.convenienceFee()).isEqualByComparingTo("11.80");
        assertThat(q.agentServiceCharge()).isEqualByComparingTo("20.00");
        // pgBase 1011.80 * 2% = 20.236 -> 20.24 ; GST 18% of 20.24 = 3.6432 -> 3.64
        assertThat(q.paymentFee()).isEqualByComparingTo("20.24");
        assertThat(q.paymentFeeGst()).isEqualByComparingTo("3.64");
        assertThat(q.pgCharges()).isEqualByComparingTo("23.88");
        assertThat(q.paidAmount()).isEqualByComparingTo("1055.68");
        assertThat(q.paidAmount().scale()).isEqualTo(2);
        assertThat(q.total()).isEqualByComparingTo("1011.80");
    }

    @Test
    void percentageCommissionIsAppliedToTicketFare() throws Exception {
        TrainClassCommission row = new TrainClassCommission();
        row.setClassCode("3A");
        row.setCommissionType("percentage");
        row.setCommissionValue(new BigDecimal("2.5"));
        when(commissions.findByClassCode("3A")).thenReturn(Optional.of(row));

        FareQuote q = calculator.quote(irctc(BASIC), "3a", false, 1);

        assertThat(q.agentServiceCharge()).isEqualByComparingTo("25.00");
        assertThat(q.paidAmount()).isEqualByComparingTo("1060.68");
    }

    @Test
    void flatCommissionIsUsedAsIs() throws Exception {
        TrainClassCommission row = new TrainClassCommission();
        row.setClassCode("SL");
        row.setCommissionType("fixed");
        row.setCommissionValue(new BigDecimal("35.505"));
        when(commissions.findByClassCode("SL")).thenReturn(Optional.of(row));

        FareQuote q = calculator.quote(irctc(BASIC), "SL", false, 1);

        assertThat(q.agentServiceCharge()).isEqualByComparingTo("35.51");
    }

    @Test
    void insuranceIsIncludedAndFeedsThePaymentFeeBase() throws Exception {
        String json = """
                {"totalFare":"1000","wpServiceCharge":"10","wpServiceTax":"1.8",
                 "travelInsuranceCharge":"0.35","travelInsuranceServiceTax":"0.06"}""";
        FareQuote q = calculator.quote(irctc(json), "SL", true, 1);

        assertThat(q.insuranceCharge()).isEqualByComparingTo("0.41");
        // base 1012.21 * 2% = 20.2442 -> 20.24 ; gst 3.6432 -> 3.64
        assertThat(q.paymentFee()).isEqualByComparingTo("20.24");
        assertThat(q.paidAmount()).isEqualByComparingTo("1056.09");
    }

    @Test
    void insuranceFallbackReadsPerPersonRateFromFareMessage() throws Exception {
        String json = """
                {"totalFare":"1000","bkgCfg":{"travelInsuranceFareMsg":"Premium Rs.0.45/person"}}""";
        FareQuote q = calculator.quote(irctc(json), "SL", true, 3);
        assertThat(q.insuranceCharge()).isEqualByComparingTo("1.35");

        FareQuote notOpted = calculator.quote(irctc(json), "SL", false, 3);
        assertThat(notOpted.insuranceCharge()).isEqualByComparingTo("0.00");
    }

    @Test
    void cancellationChargesAndRefundableAmount() throws Exception {
        FareQuote q = calculator.quote(irctc(BASIC), "SL", false, 1);
        assertThat(q.chargesPercent()).isEqualByComparingTo("10.00");
        assertThat(q.cancellationCharges()).isEqualByComparingTo("100.00");
        assertThat(q.refundableAmount()).isEqualByComparingTo("900.00");
        assertThat(q.nonRefundableCharges()).isEqualByComparingTo("11.80");
    }

    @Test
    void missingOrGarbageFieldsAreZeroAndTotalFallsBackToFare() throws Exception {
        FareQuote q = calculator.quote(irctc("{\"fare\":\"500\",\"totalFare\":\"abc\",\"wpServiceCharge\":null}"), "SL", false, 1);
        assertThat(q.totalFare()).isEqualByComparingTo("0.00");
        assertThat(q.total()).isEqualByComparingTo("500.00");
        assertThat(q.convenienceFee()).isEqualByComparingTo("0.00");
    }

    @Test
    void roundingIsHalfUp() {
        assertThat(TrainFareCalculator.percentOf(new BigDecimal("100.25"), new BigDecimal("1"))).isEqualByComparingTo("1.00");
        assertThat(TrainFareCalculator.percentOf(new BigDecimal("100.50"), new BigDecimal("1"))).isEqualByComparingTo("1.01");
        assertThat(TrainFareCalculator.round2(new BigDecimal("2.345"))).isEqualByComparingTo("2.35");
    }
}
