package com.railcab.train.booking;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.booking.dto.InfantInputDto;
import com.railcab.train.booking.dto.PassengerInputDto;
import com.railcab.train.booking.dto.TrainBookingFareRequest;
import com.railcab.train.common.TrainException;
import com.railcab.train.irctc.IrctcClient;
import com.railcab.train.irctc.IrctcProperties;
import com.railcab.train.irctc.IrctcResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class IrctcFareEnquiryTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private IrctcClient irctc;
    private IrctcFareEnquiry enquiry;

    @BeforeEach
    void setUp() {
        irctc = mock(IrctcClient.class);
        when(irctc.properties()).thenReturn(new IrctcProperties("http://irctc", "t", "tb", "u", "a", "p", "w",
                "bu", "bp", "master", "login", "txnpass"));
        enquiry = new IrctcFareEnquiry(irctc);
    }

    private static PassengerInputDto pax(String name, Integer age, String nat, String berth, String cardType,
                                         String cardNo, Boolean childBerth, Boolean noBerth, Boolean conc,
                                         String concession, String food, Boolean icard, String dob) {
        return new PassengerInputDto(name, age, "m", nat, berth, cardType, cardNo, childBerth, noBerth, conc,
                concession, food, true, false, dob, icard);
    }

    private static PassengerInputDto adult() {
        return pax(" Ravi ", 30, null, "lb", null, null, null, null, null, null, null, null, null);
    }

    private static TrainBookingFareRequest req(List<PassengerInputDto> pax, List<InfantInputDto> infants,
                                               boolean optionals, String cls, String quota) {
        return new TrainBookingFareRequest("12345", "Exp", "2030-01-15", "ndls", "bct", cls, quota, "9999999999",
                null, pax, infants, optionals ? "mmct" : null, null, optionals ? Boolean.TRUE : null,
                optionals ? "5" : null, optionals ? JSON.createObjectNode().put("gst", 1) : null,
                optionals ? Boolean.TRUE : null, optionals ? "C1" : null, optionals ? "S" : null,
                optionals ? "F" : null, optionals ? "A" : null, optionals ? "dev" : null);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> capturePayload() {
        ArgumentCaptor<Object> c = ArgumentCaptor.forClass(Object.class);
        verify(irctc).postResult(anyString(), c.capture(), any());
        return (Map<String, Object>) c.getValue();
    }

    @Test
    @SuppressWarnings("unchecked")
    void enquireBuildsPayloadAndUrlWithAllOptionals() {
        JsonNode ok = JSON.createObjectNode().put("totalCollectibleAmount", 10);
        when(irctc.postResult(anyString(), any(), any())).thenReturn(IrctcResult.ok(200, ok));

        JsonNode res = enquiry.enquire(req(List.of(adult()), List.of(new InfantInputDto(null, "Baby", "f", 1)), true, "3a", "gn"),
                "wsu", "ctx1", false, Duration.ofSeconds(3), false);

        assertThat(res).isSameAs(ok);
        Map<String, Object> p = capturePayload();
        assertThat(p).containsEntry("masterId", "master").containsEntry("wsUserLogin", "wsu")
                .containsEntry("reservationChoice", "5").containsEntry("travelInsuranceOpted", "true")
                .containsEntry("boardingStation", "MMCT").containsEntry("coachId", "C1")
                .containsEntry("ssQuotaSplitCoach", "S").containsEntry("freeCanFeesFlag", "F")
                .containsEntry("atasOpted", "A").containsEntry("agentDeviceId", "dev")
                .containsEntry("autoUpgradationSelected", "true").containsKey("gstDetails");
        List<Map<String, Object>> inf = (List<Map<String, Object>>) p.get("infantList");
        assertThat(inf.get(0)).containsEntry("infantSerialNumber", "1").containsEntry("gender", "F").containsEntry("age", "1");
        verify(irctc).postResult(eq("http://irctc/avlFareenquiry/12345/20300115/NDLS/BCT/3A/GN/Y"), any(), eq(Duration.ofSeconds(3)));
    }

    @Test
    void enquireUsesDefaultsWhenOptionalsAbsent() {
        when(irctc.postResult(anyString(), any(), any())).thenReturn(IrctcResult.ok(200, JSON.createObjectNode()));
        enquiry.enquire(req(List.of(adult()), List.of(), false, "SL", "GN"), "w", "c", true, Duration.ofSeconds(1), false);
        Map<String, Object> p = capturePayload();
        assertThat(p).containsEntry("reservationChoice", "99").containsEntry("travelInsuranceOpted", "true")
                .containsEntry("boardingStation", "NDLS").containsEntry("autoUpgradationSelected", "false")
                .doesNotContainKeys("gstDetails", "infantList", "coachId", "agentDeviceId", "atasOpted",
                        "freeCanFeesFlag", "ssQuotaSplitCoach");
    }

    @Test
    @SuppressWarnings("unchecked")
    void enquireInfantWithExplicitSerial() {
        when(irctc.postResult(anyString(), any(), any())).thenReturn(IrctcResult.ok(200, JSON.createObjectNode()));
        enquiry.enquire(req(List.of(adult()), List.of(new InfantInputDto(2, "B", "M", 0)), false, "SL", "GN"),
                "w", "c", true, Duration.ofSeconds(1), false);
        List<Map<String, Object>> inf = (List<Map<String, Object>>) capturePayload().get("infantList");
        assertThat(inf.get(0)).containsEntry("infantSerialNumber", "2");
    }

    @Test
    void transportFailuresMapToGatewayStatuses() {
        when(irctc.postResult(anyString(), any(), any()))
                .thenReturn(IrctcResult.failure(IrctcResult.Kind.TIMEOUT, 0, "t"))
                .thenReturn(IrctcResult.failure(IrctcResult.Kind.HTTP_ERROR, 500, "x"));
        TrainBookingFareRequest r = req(List.of(adult()), null, false, "SL", "GN");
        assertThatThrownBy(() -> enquiry.enquire(r, "w", "c", false, Duration.ofSeconds(1), false))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT));
        assertThatThrownBy(() -> enquiry.enquire(r, "w", "c", false, Duration.ofSeconds(1), false))
                .isInstanceOfSatisfying(TrainException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY));
    }

    @Test
    void irctcErrorsAreMapped() {
        TrainBookingFareRequest r = req(List.of(adult()), null, false, "SL", "GN");
        when(irctc.postResult(anyString(), any(), any())).thenReturn(
                IrctcResult.ok(200, JSON.createObjectNode().put("error", "bad train")),
                IrctcResult.ok(200, JSON.createObjectNode().put("errorMessage", "plain failure")),
                IrctcResult.ok(200, JSON.createObjectNode().put("errorMessage", "code 500190 here")),
                IrctcResult.ok(200, JSON.createObjectNode().put("errorMessage", "Aadhaar authentication needed")),
                IrctcResult.ok(200, JSON.createObjectNode().putNull("error").putNull("errorMessage")));
        assertThatThrownBy(() -> enquiry.enquire(r, "w", "c", false, Duration.ZERO, true))
                .isInstanceOfSatisfying(TrainException.class, e -> {
                    assertThat(e.getMessage()).isEqualTo("bad train");
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                });
        assertThatThrownBy(() -> enquiry.enquire(r, "w", "c", false, Duration.ZERO, true))
                .hasMessage("plain failure");
        assertThatThrownBy(() -> enquiry.enquire(r, "w", "c", false, Duration.ZERO, true))
                .hasMessageContaining("Aadhaar linked");
        assertThatThrownBy(() -> enquiry.enquire(r, "w", "c", false, Duration.ZERO, true))
                .hasMessageContaining("Aadhaar linked");
        assertThat(enquiry.enquire(r, "w", "c", false, Duration.ZERO, true)).isNotNull();
    }

    @Test
    void aadhaarMessageNotSpecialWhenNotInitiate() {
        when(irctc.postResult(anyString(), any(), any()))
                .thenReturn(IrctcResult.ok(200, JSON.createObjectNode().put("errorMessage", "500190")));
        assertThatThrownBy(() -> enquiry.enquire(req(List.of(adult()), null, false, "SL", "GN"), "w", "c", false, Duration.ZERO, false))
                .hasMessage("500190");
    }

    @Test
    void invalidDateRejected() {
        assertThat(IrctcFareEnquiry.normalizedDate("20300115")).isEqualTo("20300115");
        assertThatThrownBy(() -> IrctcFareEnquiry.normalizedDate("garbage")).hasMessage("Invalid journey date");
    }

    @Test
    void nullPassengersGiveEmptyList() {
        assertThat(enquiry.buildPassengerList(null, "SL", "GN")).isEmpty();
    }

    @Test
    void windowSideClassRejectsOtherBerth() {
        PassengerInputDto p = pax("A", 30, "IN", "LB", null, null, null, null, null, null, null, null, null);
        assertThatThrownBy(() -> enquiry.buildPassengerList(List.of(p), "CC", "GN")).hasMessageContaining("'WS'");
        PassengerInputDto ws = pax("A", 30, "IN", "ws", null, null, null, null, null, null, null, null, null);
        assertThat(enquiry.buildPassengerList(List.of(ws), "CC", "GN").get(0)).containsEntry("passengerBerthChoice", "WS");
    }

    @Test
    void foreignPassengerNeedsPassport() {
        PassengerInputDto noCard = pax("A", 30, "us", null, null, null, null, null, null, null, null, null, null);
        PassengerInputDto emptyNo = pax("A", 30, "us", null, "PASSPORT", " ", null, null, null, null, null, null, null);
        assertThatThrownBy(() -> enquiry.buildPassengerList(List.of(noCard), "SL", "GN")).hasMessageContaining("PASSPORT");
        assertThatThrownBy(() -> enquiry.buildPassengerList(List.of(emptyNo), "SL", "GN")).hasMessageContaining("PASSPORT");
    }

    @Test
    void foreignPassengerWithDobAndDerivedDob() {
        PassengerInputDto withDob = pax("A", 30, "us", null, "PASSPORT", "P1", null, null, null, null, null, null, "19900101");
        PassengerInputDto derived = pax("A", 30, "us", null, "PASSPORT", "P1", null, null, true, null, null, null, null);
        PassengerInputDto none = pax("A", 30, "us", null, "PASSPORT", "P1", null, null, null, null, null, null, null);
        List<Map<String, Object>> out = enquiry.buildPassengerList(List.of(withDob, derived, none), "SL", "GN");
        assertThat(out.get(0)).containsEntry("psgnConcDOB", "19900101").containsEntry("passengerCardType", "PASSPORT");
        assertThat(out.get(1).get("psgnConcDOB").toString()).endsWith("0101").hasSize(8);
        assertThat(out.get(2)).doesNotContainKey("psgnConcDOB").containsEntry("passengerIcardFlag", "true");
    }

    @Test
    void infantAgedChildHandling() {
        PassengerInputDto noBerth = pax("K", 3, null, null, null, null, null, null, null, null, null, null, null);
        PassengerInputDto flagged = pax("K", 3, null, null, null, null, true, null, null, null, null, null, null);
        PassengerInputDto withChoice = pax("K", 3, null, "lb", null, null, null, null, null, null, null, null, null);
        List<Map<String, Object>> out = enquiry.buildPassengerList(List.of(noBerth, flagged, withChoice), "SL", "GN");
        assertThat(out.get(0)).containsEntry("childBerthFlag", "FALSE").doesNotContainKey("passengerBerthChoice").containsEntry("concessionOpted", "false");
        assertThat(out.get(1)).containsEntry("childBerthFlag", "TRUE").doesNotContainKey("passengerBerthChoice");
        assertThat(out.get(2)).containsEntry("childBerthFlag", "TRUE").containsEntry("passengerBerthChoice", "LB");
    }

    @Test
    void childBetween5And11() {
        // noBerth flag true -> no berth ; childBerthFlag false -> no berth ; defaults -> berth
        PassengerInputDto withoutBerth = pax("K", 8, null, null, null, null, null, true, null, null, null, null, null);
        PassengerInputDto flagFalse = pax("K", 8, null, null, null, null, false, null, null, null, null, null, null);
        PassengerInputDto defaultBerth = pax("K", 8, null, "mb", null, null, null, null, null, "SRCTNW", null, null, null);
        PassengerInputDto defaultNoChoice = pax("K", 8, null, null, null, null, null, null, null, "BOGUS", null, null, null);
        List<Map<String, Object>> out = enquiry.buildPassengerList(
                List.of(withoutBerth, flagFalse, defaultBerth, defaultNoChoice), "SL", "GN");
        assertThat(out.get(0)).containsEntry("childBerthFlag", "FALSE").containsEntry("concessionOpted", "false");
        assertThat(out.get(1)).containsEntry("childBerthFlag", "FALSE").containsEntry("concessionOpted", "false");
        assertThat(out.get(2)).containsEntry("childBerthFlag", "TRUE").containsEntry("passengerBerthChoice", "MB").containsEntry("passengerConcession", "SRCTNW");
        assertThat(out.get(3)).containsEntry("childBerthFlag", "TRUE").doesNotContainKeys("passengerBerthChoice", "passengerConcession");
    }

    @Test
    void foodChoiceOnlyForCateringClassesAndValidCodes() {
        PassengerInputDto veg = pax("A", 30, null, null, null, null, null, null, null, "NOCONC", "v", null, null);
        PassengerInputDto bad = pax("A", 30, null, null, null, null, null, null, null, null, "z", null, null);
        PassengerInputDto empty = pax("A", 30, null, null, null, null, null, null, null, null, "", null, null);
        assertThat(enquiry.buildPassengerList(List.of(veg), "3A", "GN").get(0)).containsEntry("passengerFoodChoice", "V");
        assertThat(enquiry.buildPassengerList(List.of(veg), "SL", "GN").get(0)).doesNotContainKey("passengerFoodChoice");
        assertThat(enquiry.buildPassengerList(List.of(bad), "3A", "GN").get(0)).doesNotContainKey("passengerFoodChoice");
        assertThat(enquiry.buildPassengerList(List.of(empty), "3A", "GN").get(0)).doesNotContainKey("passengerFoodChoice");
    }

    @Test
    void indianIdCardRules() {
        PassengerInputDto tq = pax("A", 30, null, null, "PAN", "ABC", null, null, null, null, null, null, null);
        PassengerInputDto flagged = pax("A", 30, "in", null, "PAN", "ABC", null, null, null, null, null, true, null);
        PassengerInputDto nullCard = pax("A", 30, null, null, "NULL_IDCARD", "ABC", null, null, null, null, null, true, null);
        PassengerInputDto noFlag = pax("A", 30, null, null, "PAN", "ABC", null, null, null, null, null, null, null);
        assertThat(enquiry.buildPassengerList(List.of(tq), "SL", "TQ").get(0))
                .containsEntry("passengerIcardFlag", "true").containsEntry("passengerCardType", "PAN");
        assertThat(enquiry.buildPassengerList(List.of(flagged), "SL", "GN").get(0)).containsEntry("passengerCardNumber", "ABC");
        assertThat(enquiry.buildPassengerList(List.of(nullCard), "SL", "TQ").get(0)).doesNotContainKey("passengerCardType");
        assertThat(enquiry.buildPassengerList(List.of(noFlag), "SL", "GN").get(0))
                .containsEntry("passengerIcardFlag", "false").doesNotContainKey("passengerCardType");
    }
}
