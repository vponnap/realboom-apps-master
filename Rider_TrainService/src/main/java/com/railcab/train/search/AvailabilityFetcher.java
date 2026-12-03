package com.railcab.train.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.train.common.TrainException;
import com.railcab.train.irctc.IrctcCache;
import com.railcab.train.irctc.IrctcClient;
import com.railcab.train.irctc.IrctcProperties;
import com.railcab.train.irctc.IrctcResult;
import com.railcab.train.search.dto.AvailabilityEntry;
import com.railcab.train.search.dto.BerthTypeOption;
import com.railcab.train.search.dto.FoodOption;
import com.railcab.train.search.dto.QuotaAvailability;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fare and seat availability of one train/date/class/quota (a POST to IRCTC), cached for 5 minutes.
 *
 * <p>{@link #fetch} is best effort (null on any failure, so one slow combination does not sink a
 * search); {@link #fetchOrThrow} reports the failure with the proper HTTP status. All arguments must
 * already be validated: they are placed into the IRCTC URL.
 */
@Component
public class AvailabilityFetcher {

    private static final Logger log = LoggerFactory.getLogger(AvailabilityFetcher.class);
    private static final Pattern AVAILABLE_N = Pattern.compile("^AVAILABLE-(\\d+)$");

    private final IrctcClient irctc;
    private final IrctcCache<QuotaAvailability> cache = new IrctcCache<>(SearchConstants.AVAILABILITY_TTL);

    public AvailabilityFetcher(IrctcClient irctc) {
        this.irctc = irctc;
    }

    private record Outcome(QuotaAvailability value, TrainException error) {
    }

    /**
     * Label for a raw IRCTC availability status: "AVAILABLE-n" is "Few Seats" up to 10 and
     * "Available" above, RAC and waiting-list statuses are labelled, anything else is "Not Available".
     */
    public static String parseAvailabilityLabel(String status) {
        String s = status == null ? "" : status.trim().toUpperCase();
        Matcher m = AVAILABLE_N.matcher(s);
        if (m.matches()) {
            return parseCount(m.group(1)) <= SearchConstants.FEW_SEATS_THRESHOLD
                    ? SearchConstants.LABEL_FEW_SEATS : SearchConstants.LABEL_AVAILABLE;
        }
        if (s.startsWith("RAC")) {
            return SearchConstants.LABEL_RAC;
        }
        if (s.contains("WL")) {
            return SearchConstants.LABEL_WAITLIST;
        }
        return SearchConstants.LABEL_NOT_AVAILABLE;
    }

    private static long parseCount(String digits) {
        try {
            return Long.parseLong(digits);
        } catch (NumberFormatException e) {
            return Long.MAX_VALUE;
        }
    }

    /** The "not fetched yet" placeholder: every field empty and {@code dataFetched=false}. */
    public static QuotaAvailability nullQuota() {
        return new QuotaAvailability(
                null, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null,
                List.of(),
                null, null, null, null, null,
                null, null,
                false, null, null);
    }

    private static String cacheKey(String trainNo, String date, String frm, String to, String cls, String quota) {
        return "avl:" + trainNo + ":" + date + ":" + frm + ":" + to + ":" + cls + ":" + quota;
    }

    /** Drops the cached entry so the next fetch goes to IRCTC. */
    public void evict(String trainNo, String date, String frm, String to, String cls, String quota) {
        cache.delete(cacheKey(trainNo, date, frm, to, cls, quota));
    }

    /** Best effort fetch; {@code null} when IRCTC gave no usable answer. */
    public QuotaAvailability fetch(String trainNo, String date, String frm, String to, String cls, String quota) {
        return load(trainNo, date, frm, to, cls, quota).value();
    }

    /**
     * Fetch that must succeed.
     *
     * @throws TrainException 504 on timeout, 503 when the circuit is open, 502 otherwise
     */
    public QuotaAvailability fetchOrThrow(String trainNo, String date, String frm, String to, String cls, String quota) {
        Outcome o = load(trainNo, date, frm, to, cls, quota);
        if (o.error() != null) {
            throw o.error();
        }
        return o.value();
    }

    private Outcome load(String trainNo, String date, String frm, String to, String cls, String quota) {
        String key = cacheKey(trainNo, date, frm, to, cls, quota);
        QuotaAvailability cached = cache.get(key);
        if (cached != null) {
            return new Outcome(cached, null);
        }

        IrctcProperties props = irctc.properties();
        String url = props.baseUrl() + SearchConstants.PATH_AVAILABILITY
                + trainNo + "/" + date + "/" + frm + "/" + to + "/" + cls + "/" + quota + "/N";
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("masterId", props.masterId());
        body.put("enquiryType", "3");
        body.put("moreThanOneDay", "true");
        body.put("wsUserLogin", props.wsUserLogin());
        body.put("wsUserTransactionPassword", props.wsTxnPass());

        IrctcResult result = irctc.postResult(url, body, SearchConstants.AVAILABILITY_TIMEOUT);
        if (!result.isOk() || result.body() == null) {
            log.debug("Availability call for train {} {} {} failed: {}", trainNo, cls, quota, result.kind());
            return new Outcome(null, IrctcFailureMapper.toException(result, "checking seat availability"));
        }

        QuotaAvailability parsed = parse(result.body());
        if (parsed == null) {
            // IRCTC answered with an error and no data (credentials, booking window closed, ...). That
            // is not a confirmation that the quota is empty, so the caller keeps dataFetched=false.
            log.debug("IRCTC returned an error without data for train {} {} {}", trainNo, cls, quota);
            return new Outcome(null, new TrainException(
                    "IRCTC could not provide availability for this train.", HttpStatus.BAD_GATEWAY));
        }
        cache.set(key, parsed);
        return new Outcome(parsed, null);
    }

    /**
     * Parses an IRCTC fare/availability response.
     *
     * @return the parsed result, or {@code null} for an IRCTC error payload carrying neither a fare nor
     *         availability days
     */
    static QuotaAvailability parse(JsonNode data) {
        JsonNode bkgCfg = data.path("bkgCfg");
        boolean hasFare = JsonFields.present(data.path("totalCollectibleAmount"));
        JsonNode avlDayListNode = data.path("avlDayList");
        boolean hasAvlDays = avlDayListNode.isArray() && !avlDayListNode.isEmpty();
        String errorMessage = JsonFields.text(data, "errorMessage");
        if (errorMessage != null && !hasFare && !hasAvlDays) {
            return null;
        }

        List<AvailabilityEntry> availability = new ArrayList<>();
        if (avlDayListNode.isArray()) {
            for (JsonNode e : avlDayListNode) {
                String status = e.path("availablityStatus").asText("");
                availability.add(new AvailabilityEntry(
                        e.path("availablityDate").asText(""),
                        status,
                        JsonFields.text(e, "reasonType"),
                        JsonFields.text(e, "availablityType"),
                        JsonFields.text(e, "currentBkgFlag"),
                        JsonFields.text(e, "wlType"),
                        JsonFields.text(e, "delayFlag"),
                        JsonFields.text(e, "delay"),
                        parseAvailabilityLabel(status)));
            }
        }

        List<String> applicableBerthTypes = null;
        JsonNode berthTypesNode = bkgCfg.path("applicableBerthTypes");
        if (berthTypesNode.isArray()) {
            applicableBerthTypes = new ArrayList<>();
            for (JsonNode b : berthTypesNode) {
                applicableBerthTypes.add(b.asText());
            }
        }

        List<BerthTypeOption> dropdown = null;
        if (applicableBerthTypes != null && !applicableBerthTypes.isEmpty()) {
            dropdown = new ArrayList<>();
            for (String code : applicableBerthTypes) {
                String label = SearchConstants.BERTH_LABELS.get(code);
                if (label != null) {
                    dropdown.add(new BerthTypeOption(code, label));
                }
            }
        }

        List<String> foodDetails = null;
        JsonNode foodDetailsNode = bkgCfg.path("foodDetails");
        if (foodDetailsNode.isArray()) {
            foodDetails = new ArrayList<>();
            for (JsonNode f : foodDetailsNode) {
                foodDetails.add(f.asText());
            }
        }

        FoodOption foodOption = null;
        JsonNode foodOptionNode = bkgCfg.path("foodOption");
        if (foodOptionNode.isObject()) {
            foodOption = new FoodOption(
                    JsonFields.text(foodOptionNode, "optionValue"),
                    JsonFields.text(foodOptionNode, "label"),
                    JsonFields.text(foodOptionNode, "desc"));
        }

        return new QuotaAvailability(
                JsonFields.money(data, "totalCollectibleAmount"),
                JsonFields.money(data, "baseFare"),
                JsonFields.money(data, "tatkalFare"),
                JsonFields.money(data, "totalFare"),
                JsonFields.money(data, "superfastCharge"),
                JsonFields.money(data, "fuelAmount"),
                JsonFields.money(data, "reservationCharge"),
                JsonFields.money(data, "cateringCharge"),
                JsonFields.money(data, "otherCharge"),
                JsonFields.money(data, "totalConcession"),
                JsonFields.money(data, "serviceTax"),
                JsonFields.money(data, "wpServiceCharge"),
                JsonFields.money(data, "wpServiceTax"),
                JsonFields.boolFromText(bkgCfg, "travelInsuranceEnabled"),
                JsonFields.text(bkgCfg, "travelInsuranceFareMsg"),
                JsonFields.money(data, "travelInsuranceCharge"),
                JsonFields.money(data, "travelInsuranceServiceTax"),
                JsonFields.integer(data, "insuredPsgnCount"),
                availability,
                JsonFields.bool(bkgCfg, "seniorCitizenApplicable"),
                JsonFields.boolFromText(bkgCfg, "foodChoiceEnabled"),
                foodDetails,
                foodOption,
                bkgCfg.path("childBerthMandatory").asBoolean(false),
                applicableBerthTypes,
                dropdown,
                true,
                System.currentTimeMillis(),
                JsonFields.integer(bkgCfg, "maxARPDays"));
    }
}
