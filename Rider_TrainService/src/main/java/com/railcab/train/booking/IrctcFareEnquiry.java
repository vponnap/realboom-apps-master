package com.railcab.train.booking;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.train.booking.dto.InfantInputDto;
import com.railcab.train.booking.dto.PassengerInputDto;
import com.railcab.train.booking.dto.TrainBookingFareRequest;
import com.railcab.train.common.TrainException;
import com.railcab.train.irctc.IrctcClient;
import com.railcab.train.irctc.IrctcDateUtils;
import com.railcab.train.irctc.IrctcProperties;
import com.railcab.train.irctc.IrctcResult;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Builds and sends the IRCTC {@code avlFareenquiry} call that both {@code validate-fare} and
 * {@code initiate} are based on, and maps IRCTC failures to {@link TrainException}s. Passenger
 * rules (berth choice, passport for foreign passengers, child berth handling, concessions, food)
 * are ported from the Aditya {@code buildPassengerList}.
 */
@Component
public class IrctcFareEnquiry {

    private final IrctcClient irctc;

    /**
     * @param irctc the IRCTC transport
     */
    public IrctcFareEnquiry(IrctcClient irctc) {
        this.irctc = irctc;
    }

    /**
     * Calls IRCTC and returns its answer, or throws.
     *
     * @param body                the request
     * @param wsUserLogin         the caller's own linked IRCTC login
     * @param clientTransactionId the transaction id sent to IRCTC
     * @param insuranceDefault    insurance flag used when the client did not say
     * @param timeout             call timeout
     * @param initiate            true when called for a booking (changes one error message)
     * @return the IRCTC answer
     * @throws TrainException 400/422 when IRCTC rejects the enquiry, 502/504 when it cannot be reached
     */
    public JsonNode enquire(TrainBookingFareRequest body, String wsUserLogin, String clientTransactionId,
                            boolean insuranceDefault, Duration timeout, boolean initiate) {
        String date = normalizedDate(body.journeyDate());
        String jClass = body.jClass().toUpperCase(Locale.ROOT);
        String jQuota = body.jQuota().toUpperCase(Locale.ROOT);
        String from = body.fromStn().toUpperCase(Locale.ROOT);
        String to = body.toStn().toUpperCase(Locale.ROOT);
        IrctcProperties props = irctc.properties();

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("masterId", props.masterId());
        payload.put("wsUserLogin", wsUserLogin);
        payload.put("wsUserTransactionPassword", props.wsTxnPass());
        payload.put("enquiryType", "3");
        payload.put("moreThanOneDay", "false");
        payload.put("clientTransactionId", clientTransactionId);
        payload.put("mobileNumber", body.mobileNumber());
        payload.put("reservationChoice", body.reservationChoice() != null ? body.reservationChoice() : "99");
        payload.put("ticketType", "E");
        payload.put("reservationMode", "WS_TA_B2C");
        boolean insurance = body.travelInsuranceOpted() != null ? body.travelInsuranceOpted() : insuranceDefault;
        payload.put("travelInsuranceOpted", String.valueOf(insurance));
        payload.put("boardingStation", (body.boardingPoint() != null ? body.boardingPoint() : body.fromStn()).toUpperCase(Locale.ROOT));
        payload.put("reservationUptoStation", to);
        payload.put("passengerList", buildPassengerList(body.passengers(), jClass, jQuota));
        payload.put("ignoreChoiceIfWl", "false");
        payload.put("autoUpgradationSelected", String.valueOf(Boolean.TRUE.equals(body.autoUpgradationSelected())));
        payload.put("gnToCkOpted", "false");
        payload.put("onwardFlag", "N");
        payload.put("clusterFlag", "N");
        payload.put("cod", "false");
        if (body.gstDetails() != null) {
            payload.put("gstDetails", body.gstDetails());
        }
        if (body.infantList() != null && !body.infantList().isEmpty()) {
            payload.put("infantList", buildInfantList(body.infantList()));
        }
        if (body.coachId() != null) {
            payload.put("coachId", body.coachId());
        }
        if (body.ssQuotaSplitCoach() != null) {
            payload.put("ssQuotaSplitCoach", body.ssQuotaSplitCoach());
        }
        if (body.freeCanFeesFlag() != null) {
            payload.put("freeCanFeesFlag", body.freeCanFeesFlag());
        }
        if (body.atasOpted() != null) {
            payload.put("atasOpted", body.atasOpted());
        }
        if (body.agentDeviceId() != null) {
            payload.put("agentDeviceId", body.agentDeviceId());
        }

        String url = props.baseUrl() + "/avlFareenquiry/" + body.trainNo() + "/" + date + "/" + from + "/" + to
                + "/" + jClass + "/" + jQuota + "/Y";
        IrctcResult result = irctc.postResult(url, payload, timeout);
        if (!result.isOk()) {
            HttpStatus status = result.kind() == IrctcResult.Kind.TIMEOUT ? HttpStatus.GATEWAY_TIMEOUT : HttpStatus.BAD_GATEWAY;
            throw new TrainException("IRCTC service unavailable", status);
        }
        checkIrctcError(result.body(), initiate);
        return result.body();
    }

    /**
     * Normalises a journey date to {@code yyyyMMdd}.
     *
     * @throws TrainException 400 when the date is not a valid date
     */
    public static String normalizedDate(String journeyDate) {
        String normalized = IrctcDateUtils.normalizeDate(journeyDate);
        if (normalized == null) {
            throw new TrainException("Invalid journey date");
        }
        return normalized;
    }

    private static void checkIrctcError(JsonNode result, boolean initiate) {
        JsonNode error = result.get("error");
        if (error != null && !error.isNull()) {
            throw new TrainException(error.asText(), HttpStatus.BAD_REQUEST);
        }
        JsonNode errorMessage = result.get("errorMessage");
        if (errorMessage != null && !errorMessage.isNull()) {
            String msg = errorMessage.asText();
            if (initiate && (msg.contains("500190") || msg.contains("Aadhaar authentication"))) {
                throw new TrainException("Your IRCTC account does not have Aadhaar linked. Please link Aadhaar on irctc.co.in and retry.",
                        HttpStatus.UNPROCESSABLE_ENTITY);
            }
            throw new TrainException(msg, HttpStatus.UNPROCESSABLE_ENTITY);
        }
    }

    /**
     * Ports the Aditya passenger-list builder.
     *
     * @throws TrainException 400 for an invalid berth choice or a foreign passenger without a passport
     */
    List<Map<String, Object>> buildPassengerList(List<PassengerInputDto> passengers, String jClass, String jQuota) {
        List<Map<String, Object>> list = new ArrayList<>();
        if (passengers == null) {
            return list;
        }
        boolean cateringAvailable = BookingConstants.CATERING_CLASSES.contains(jClass);
        for (int i = 0; i < passengers.size(); i++) {
            PassengerInputDto p = passengers.get(i);
            int age = p.passengerAge() != null ? p.passengerAge() : 0;
            String name = p.passengerName() != null ? p.passengerName().trim() : "";
            String nationality = (p.passengerNationality() != null ? p.passengerNationality() : "IN").toUpperCase(Locale.ROOT);
            String berthChoice = (p.passengerBerthChoice() != null ? p.passengerBerthChoice() : "").trim().toUpperCase(Locale.ROOT);
            String cardType = p.passengerCardType() != null ? p.passengerCardType() : "";
            String cardNumber = (p.passengerCardNumber() != null ? p.passengerCardNumber() : "").trim();

            if (BookingConstants.WINDOW_SIDE_ONLY_CLASSES.contains(jClass) && !berthChoice.isEmpty() && !berthChoice.equals("WS")) {
                throw new TrainException("For " + jClass + " class, valid berth choice is 'WS' (Window Side)");
            }
            if (!nationality.equals("IN") && (!cardType.equals("PASSPORT") || cardNumber.isEmpty())) {
                throw new TrainException("Passenger " + (i + 1) + " must provide a valid PASSPORT for nationality " + nationality);
            }

            Map<String, Object> obj = new LinkedHashMap<>();
            obj.put("passengerSerialNumber", String.valueOf(i + 1));
            obj.put("passengerName", name);
            obj.put("passengerAge", String.valueOf(age));
            obj.put("passengerGender", p.passengerGender().toUpperCase(Locale.ROOT));
            obj.put("passengerNationality", nationality);

            if (p.passengerBedrollChoice() != null) {
                obj.put("passengerBedrollChoice", String.valueOf(p.passengerBedrollChoice()));
            }
            if (p.concessionOpted() != null) {
                obj.put("concessionOpted", String.valueOf(p.concessionOpted()));
            }
            if (p.forGoConcessionOpted() != null) {
                obj.put("forGoConcessionOpted", String.valueOf(p.forGoConcessionOpted()));
            }

            if (age < 5) {
                boolean wantsBerth = Boolean.TRUE.equals(p.childBerthFlag()) || !berthChoice.isEmpty();
                obj.put("childBerthFlag", wantsBerth ? "TRUE" : "FALSE");
                if (wantsBerth && !berthChoice.isEmpty()) {
                    obj.put("passengerBerthChoice", berthChoice);
                } else {
                    obj.remove("passengerBerthChoice");
                }
                obj.put("concessionOpted", "false");
            } else if (age <= 11) {
                boolean wantsBerth = resolveChildBerth(p);
                obj.put("childBerthFlag", wantsBerth ? "TRUE" : "FALSE");
                if (!wantsBerth) {
                    obj.put("concessionOpted", "false");
                } else {
                    if (!berthChoice.isEmpty()) {
                        obj.put("passengerBerthChoice", berthChoice);
                    }
                    putConcession(obj, p);
                }
            } else {
                if (!berthChoice.isEmpty()) {
                    obj.put("passengerBerthChoice", berthChoice);
                }
                putConcession(obj, p);
            }

            if (cateringAvailable && p.passengerFoodChoice() != null && !p.passengerFoodChoice().isEmpty()) {
                String fc = p.passengerFoodChoice().toUpperCase(Locale.ROOT);
                if (BookingConstants.VALID_FOOD_CHOICES.contains(fc)) {
                    obj.put("passengerFoodChoice", fc);
                }
            }

            if (!nationality.equals("IN")) {
                obj.put("passengerIcardFlag", "true");
                obj.put("passengerCardType", "PASSPORT");
                obj.put("passengerCardNumber", cardNumber);
                if (p.psgnConcDOB() != null) {
                    obj.put("psgnConcDOB", p.psgnConcDOB());
                } else if (Boolean.TRUE.equals(p.concessionOpted())) {
                    obj.put("psgnConcDOB", (java.time.Year.now().getValue() - age) + "0101");
                }
            } else {
                obj.put("passengerIcardFlag", String.valueOf(Boolean.TRUE.equals(p.passengerIcardFlag())));
                boolean hasCard = !cardType.isEmpty() && !cardType.equals("NULL_IDCARD") && !cardNumber.isEmpty();
                if (hasCard && ("TQ".equals(jQuota) || Boolean.TRUE.equals(p.passengerIcardFlag()))) {
                    obj.put("passengerIcardFlag", "true");
                    obj.put("passengerCardType", cardType);
                    obj.put("passengerCardNumber", cardNumber);
                }
            }

            obj.entrySet().removeIf(e -> "".equals(e.getValue()));
            list.add(obj);
        }
        return list;
    }

    private static void putConcession(Map<String, Object> obj, PassengerInputDto p) {
        if (p.passengerConcession() != null && BookingConstants.VALID_CONCESSIONS.contains(p.passengerConcession())) {
            obj.put("passengerConcession", p.passengerConcession());
        }
    }

    private static boolean resolveChildBerth(PassengerInputDto p) {
        if (p.isChildWithoutBerth() != null) {
            return !p.isChildWithoutBerth();
        }
        if (p.childBerthFlag() != null) {
            return p.childBerthFlag();
        }
        return true;
    }

    private static List<Map<String, Object>> buildInfantList(List<InfantInputDto> infants) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (int i = 0; i < infants.size(); i++) {
            InfantInputDto inf = infants.get(i);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("infantSerialNumber", String.valueOf(inf.infantSerialNumber() != null ? inf.infantSerialNumber() : i + 1));
            m.put("name", inf.name());
            m.put("gender", inf.gender().toUpperCase(Locale.ROOT));
            m.put("age", String.valueOf(inf.age()));
            out.add(m);
        }
        return out;
    }
}
