package com.railcab.train.search;

import com.railcab.train.search.dto.ClassData;
import com.railcab.train.search.dto.QuotaAvailability;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure helpers that lay fetched per-quota availability out into the per-class structure of the
 * search and availability responses.
 */
final class AvailabilityAssembler {

    private AvailabilityAssembler() {
    }

    /** One class/quota combination to fetch. */
    record ClassQuota(String trainClass, String quota) {
    }

    /** Class-major, quota-minor list of the combinations to fetch. */
    static List<ClassQuota> pairs(List<String> classes, List<String> quotas) {
        List<ClassQuota> pairs = new ArrayList<>();
        for (String cls : classes) {
            for (String quota : quotas) {
                pairs.add(new ClassQuota(cls, quota));
            }
        }
        return pairs;
    }

    /** Quota map where every requested quota holds the "not fetched" placeholder. */
    static Map<String, QuotaAvailability> placeholders(List<String> quotas) {
        Map<String, QuotaAvailability> m = new LinkedHashMap<>();
        for (String q : quotas) {
            m.put(q, AvailabilityFetcher.nullQuota());
        }
        return m;
    }

    /**
     * Merges fetched results into per-class quota maps. {@code settled.get(i)} is the result for
     * {@code pairs.get(i)}; a null result leaves the placeholder in place (so the client can retry).
     *
     * @return class code to quota map, in class order
     */
    static Map<String, Map<String, QuotaAvailability>> merge(
            List<String> classes, List<String> quotas, List<ClassQuota> pairs, List<QuotaAvailability> settled) {
        Map<String, Map<String, QuotaAvailability>> byClass = new LinkedHashMap<>();
        for (String cls : classes) {
            byClass.put(cls, placeholders(quotas));
        }
        for (int i = 0; i < pairs.size() && i < settled.size(); i++) {
            QuotaAvailability q = settled.get(i);
            if (q != null) {
                byClass.get(pairs.get(i).trainClass()).put(pairs.get(i).quota(), q);
            }
        }
        return byClass;
    }

    /** Wraps merged data into {@link ClassData} in class order. */
    static List<ClassData> toClassData(List<String> classes, Map<String, Map<String, QuotaAvailability>> merged) {
        List<ClassData> out = new ArrayList<>();
        for (String cls : classes) {
            out.add(new ClassData(cls, merged.get(cls)));
        }
        return out;
    }

    /**
     * Applies the "hide unavailable" filter: drops quotas IRCTC confirmed as not bookable
     * (fetched, no fare), keeps unfetched placeholders so the client can retry, then drops classes
     * left with no quota.
     */
    static List<ClassData> hideUnavailable(List<ClassData> classes) {
        List<ClassData> out = new ArrayList<>();
        for (ClassData cd : classes) {
            Map<String, QuotaAvailability> kept = new LinkedHashMap<>();
            for (Map.Entry<String, QuotaAvailability> e : cd.quotas().entrySet()) {
                QuotaAvailability q = e.getValue();
                if (!(q.dataFetched() && q.fare() == null)) {
                    kept.put(e.getKey(), q);
                }
            }
            if (!kept.isEmpty()) {
                out.add(new ClassData(cd.trainClass(), kept));
            }
        }
        return out;
    }
}
