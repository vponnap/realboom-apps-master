package com.railcab.train.booking;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.station.StationDirectory;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BookingViewMapperTest {

    private final StationDirectory stations = mock(StationDirectory.class);
    private final BookingViewMapper mapper = new BookingViewMapper(new BookingJson(new ObjectMapper()), stations);

    private static TrainBooking booking(String passengers, String response) {
        TrainBooking b = new TrainBooking();
        b.setTrainNo("12345");
        b.setJourneyDate(LocalDate.of(2030, 1, 15));
        b.setFromStn("NDLS");
        b.setToStn("BCT");
        b.setBoardingPoint("MTJ");
        b.setPassengers(passengers);
        b.setBookingResponse(response);
        return b;
    }

    @Test
    @SuppressWarnings("unchecked")
    void listItemMergesPassengerStatusAndComputesTimes() {
        String pax = "[{\"passengerName\":\"A\"},{\"passengerName\":\"B\"},{\"passengerName\":\"C\"},\"junk\"]";
        String resp = "{\"psgnDtlList\":[{\"currentStatus\":\"CAN\"},{\"currentStatus\":\"CNF\"},{\"currentStatus\":null}],"
                + "\"departureTime\":\"21:30\",\"destArrvDate\":\"16-01-2030 06:05:00.0\"}";
        Map<String, Object> m = mapper.listItem(booking(pax, resp), Map.of("NDLS", "New Delhi"));

        assertThat(m).containsEntry("journey_date", "20300115").containsEntry("fromStationName", "New Delhi")
                .containsEntry("toStationName", "BCT").containsEntry("boardingPointName", "MTJ")
                .containsEntry("trainDate", "2030-01-15").containsEntry("trainTime", "21:30")
                .containsEntry("trainDatetime", "2030-01-15 21:30:00")
                .containsEntry("trainDestDate", "2030-01-16").containsEntry("trainDestTime", "06:05")
                .containsEntry("trainDestDatetime", "2030-01-16 06:05:00")
                .containsEntry("has_linked_cab", false);
        List<Map<String, Object>> ps = (List<Map<String, Object>>) m.get("passengers");
        assertThat(ps).hasSize(4);
        assertThat(ps.get(0)).containsEntry("currentStatus", "CAN").containsEntry("cancelled", true);
        assertThat(ps.get(1)).containsEntry("currentStatus", "CNF").containsEntry("cancelled", false);
        assertThat(ps.get(2)).containsEntry("cancelled", false);
        assertThat(ps.get(3)).containsEntry("cancelled", false);
    }

    @Test
    @SuppressWarnings("unchecked")
    void listItemWithoutResponseOrBoardingPoint() {
        TrainBooking b = booking("[{\"n\":1}]", null);
        b.setBoardingPoint(null);
        b.setJourneyDate(null);
        Map<String, Object> m = mapper.listItem(b, Map.of());
        assertThat(m.get("boardingPointName")).isNull();
        assertThat(m.get("journey_date")).isNull();
        assertThat(m.get("trainDate")).isNull();
        assertThat(m.get("trainDatetime")).isNull();
        assertThat(m.get("trainDestDate")).isNull();
        assertThat(((List<Map<String, Object>>) m.get("passengers")).get(0)).containsEntry("cancelled", false);
    }

    @Test
    @SuppressWarnings("unchecked")
    void passengerListFromAlternateResponseKeyAndNoPassengers() {
        String resp = "{\"passengerList\":[{\"currentStatus\":\"CNF\"}]}";
        Map<String, Object> m = mapper.listItem(booking("[{\"n\":1},{\"n\":2}]", resp), Map.of());
        List<Map<String, Object>> ps = (List<Map<String, Object>>) m.get("passengers");
        assertThat(ps.get(0)).containsEntry("currentStatus", "CNF");
        assertThat(ps.get(1)).containsEntry("cancelled", false);

        Map<String, Object> none = mapper.listItem(booking(null, "{\"psgnDtlList\":\"notArray\"}"), Map.of());
        assertThat((List<?>) none.get("passengers")).isEmpty();
        Map<String, Object> nonArray = mapper.listItem(booking("{\"a\":1}", null), Map.of());
        assertThat((List<?>) nonArray.get("passengers")).isEmpty();
        Map<String, Object> badBr = mapper.listItem(booking("[{\"n\":1}]", "{\"psgnDtlList\":\"x\"}"), Map.of());
        assertThat((List<Map<String, Object>>) badBr.get("passengers")).hasSize(1);
    }

    @Test
    void detailExposesFieldsButNotInternalNonce() {
        TrainBooking b = booking("[{\"n\":1}]", "{\"departureTime\":\"10:00\"}");
        b.setPnr("PNR1");
        b.setClientTxnId("tx");
        Map<String, Object> m = mapper.detail(b);
        assertThat(m).containsEntry("pnr", "PNR1").containsEntry("client_txn_id", "tx")
                .containsEntry("trainDatetime", "2030-01-15 10:00:00").containsKey("passengers_with_status")
                .containsKey("irctc_live_details").containsKey("cab_journey_types_booked");
        assertThat(m.get("irctc_live_details")).isNull();
        assertThat(m).doesNotContainKey("callback_nonce");
        assertThat(m.get("gst_details")).isNull();
    }

    @Test
    void stationNamesDelegatesToDirectory() {
        when(stations.codeToNameMap()).thenReturn(Map.of("A", "B"));
        assertThat(mapper.stationNames()).containsEntry("A", "B");
    }

    @Test
    void parseDestArrivalHandlesMalformedInput() {
        assertThat(BookingViewMapper.parseDestArrival(null)).isNull();
        assertThat(BookingViewMapper.parseDestArrival("  ")).isNull();
        assertThat(BookingViewMapper.parseDestArrival("16-01-2030")).isNull();
        assertThat(BookingViewMapper.parseDestArrival("16/01/2030 06:05")).isNull();
        assertThat(BookingViewMapper.parseDestArrival("16-01-2030 06:05")).containsExactly("2030-01-16", "06:05");
        assertThat(BookingViewMapper.parseDestArrival("16-01-2030 6:5")).containsExactly("2030-01-16", "6:5");
    }

    @Test
    void amountsAreCodeAndValueInTheRowsCurrency_andAMissingAmountStaysNull() {
        TrainBooking b = booking("[]", null);
        b.setTotalAmount(new java.math.BigDecimal("1100.5"));
        b.setTotalAmountCurrency("INR");
        b.setRefundAmount(new java.math.BigDecimal("20"));
        b.setRefundAmountCurrency("AED");

        Map<String, Object> list = mapper.listItem(b, Map.of());
        Map<String, Object> detail = mapper.detail(b);

        assertThat(list.get("total_amount")).isEqualTo(com.railcab.train.common.money.Money.of(new java.math.BigDecimal("1100.50"), "INR"));
        assertThat(list.get("paid_amount")).isNull();
        assertThat(detail.get("refund_amount")).isEqualTo(com.railcab.train.common.money.Money.of(new java.math.BigDecimal("20"), "AED"));
        assertThat(detail.get("payment_fee_pct")).isNull();
    }
}
