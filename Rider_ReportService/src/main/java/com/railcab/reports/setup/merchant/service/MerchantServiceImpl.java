package com.railcab.reports.setup.merchant.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.systemconfig.repository.SystemConfigurationRepository;
import com.railcab.reports.setup.merchant.model.MerchantDirectoryEntry;
import com.railcab.reports.setup.merchant.repository.MerchantDirectoryRepository;
import com.railcab.reports.setup.merchant.repository.MerchantDirectorySearchFilter;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClient;
import java.time.Instant;
import java.util.*;

@Service
@Slf4j
public class MerchantServiceImpl implements MerchantService {

    private final WebClient webClient;
    private final MerchantDirectoryRepository merchantDirectoryRepository;
    private final SystemConfigurationRepository systemConfigurationRepository;

    public MerchantServiceImpl(
        @Qualifier("reportsWebClient") WebClient webClient,
        MerchantDirectoryRepository merchantDirectoryRepository,
        SystemConfigurationRepository systemConfigurationRepository) {
        this.webClient = webClient;
        this.merchantDirectoryRepository = merchantDirectoryRepository;
        this.systemConfigurationRepository = systemConfigurationRepository;
    }

    @Override
    public List<String> getAllMerchantIds() {
        return merchantDirectoryRepository.findAllMids();
    }

    @Override
    public List<String> getAllMerchantIds(String productName) {
        return merchantDirectoryRepository.findAllMidsByProductName(productName);
    }

    @Override
    public MerchantDirectoryEntry getMerchantDirectoryEntry(CommonRequestObject requestObj) {
        if (requestObj == null || requestObj.getRequestObject() == null) {
            return null;
        }
        String id = extractLookupValue(requestObj.getRequestObject(), ReportsConstants.ID, "merchantId", "mid");
        if (!StringUtils.hasText(id)) {
            return null;
        }
        String productName = requestObj.getProductName();
        if (!StringUtils.hasText(productName) && requestObj.getRequestObject() instanceof Map<?, ?> filters) {
            Object value = filters.get("productName");
            productName = value != null ? value.toString() : null;
        }
        return merchantDirectoryRepository.findByIdentity(id, productName).orElse(null);
    }

    @Override
    public List<MerchantDirectoryEntry> getMerchantDirectory(CommonRequestObject requestObj) {
        Object requestObject = requestObj != null ? requestObj.getRequestObject() : null;
        String merchantId = null;
        String mid = null;
        String merchantName = null;
        String merchantStatus = null;
        String status = null;
        String tenantId = null;
        String organizationId = null;
        Object requestProductName = null;
        if (requestObject instanceof Map<?, ?> filters) {
            requestProductName = filters.get("productName");
            merchantId = textValue(filters.get("merchantId"));
            mid = textValue(filters.get("mid"));
            merchantName = textValue(filters.get("merchantName"));
            merchantStatus = textValue(filters.get("merchantStatus"));
            status = textValue(filters.get("status"));
            tenantId = textValue(filters.get("tenantId"));
            organizationId = textValue(filters.get("organizationId"));
        }
        String productName = requestObj != null && StringUtils.hasText(requestObj.getProductName())
            ? requestObj.getProductName()
            : textValue(requestProductName);
        MerchantDirectorySearchFilter filter = new MerchantDirectorySearchFilter(
                productName, merchantId, mid, merchantName, merchantStatus, status, tenantId, organizationId);
        int page = requestObj != null && requestObj.getPage() != null && requestObj.getPage() >= 0
            ? requestObj.getPage()
            : 0;
        int size = requestObj != null && requestObj.getSize() != null && requestObj.getSize() > 0
            ? Math.min(requestObj.getSize(), 1000)
            : 1000;
        return merchantDirectoryRepository.search(filter, page, size);
    }

    private String textValue(Object value) {
        return value != null && StringUtils.hasText(value.toString()) ? value.toString() : null;
    }

    private String extractLookupValue(Object requestObject, String... keys) {
        if (requestObject instanceof String value) {
            return value;
        }
        if (requestObject instanceof Map<?, ?> filters) {
            for (String key : keys) {
                Object value = filters.get(key);
                if (value != null && StringUtils.hasText(value.toString())) {
                    return value.toString();
                }
            }
        }
        return null;
    }

    @Override
    public Object getMerchantDetails(Map<String, Object> requestPayload) {
        log.info("Entered getMerchantDetails service");
        try {
            Map<String, Object> requestObject = (Map<String, Object>) requestPayload.get("requestObject");
            if (requestObject == null) {
                throw new RuntimeException("requestObject is missing");
            }

            String url = (String) requestObject.get("merchantConfigEndpoint");
            if (!StringUtils.hasText(url)) {
                throw new RuntimeException("merchantConfigEndpoint is missing");
            }

            String token = (String) requestObject.get("authToken");
            if (token != null) {
                token = token.trim();
            }
            final String finalToken = token;

            Object body = requestObject.getOrDefault("body", new HashMap<>());
            String productName = (String) requestObject.get("productName");
            if (!StringUtils.hasText(productName)) {
                log.warn("productName not in request - looking up via SystemConfig for url: {}", url);
                productName = getProductNameFromSystemConfig(url);
            }

            Object response = webClient.post()
                .uri(url)
                .headers(headers -> {
                    headers.add("X-Correlation-Id", UUID.randomUUID().toString());
                    headers.add(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
                    if (StringUtils.hasText(finalToken)) {
                        if (finalToken.startsWith("Bearer ")) {
                            headers.set(HttpHeaders.AUTHORIZATION, finalToken);
                        } else {
                            headers.setBearerAuth(finalToken);
                        }
                    }
                })
                .bodyValue(body)
                .retrieve()
                .bodyToMono(Object.class)
                .block();

            Object data = extractMerchantRecords(response);

            ObjectMapper objectMapper = new ObjectMapper();
            List<MerchantDirectoryEntry> merchantList = toMerchantDirectoryEntries(data, objectMapper);

            merchantList = Optional.ofNullable(merchantList).orElse(Collections.emptyList());
            if (!merchantList.isEmpty()) {
                SaveSummary saveSummary = upsertMerchantDirectory(productName, merchantList);
                log.info("Merchant directory synced. productName: {}, fetched: {}, saved: {}, skipped: {}",
                    productName, merchantList.size(), saveSummary.saved(), saveSummary.skipped());
            } else {
                log.warn("merchant directory response empty - nothing saved");
            }
            return response;
        } catch (Exception e) {
            log.error("Exception in getMerchantDetails: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to fetch merchant details: " + e.getMessage(), e);
        }
    }

    private Object extractMerchantRecords(Object response) {
        if (response instanceof List<?>) {
            return response;
        }
        if (response instanceof Map<?, ?> responseMap) {
            Object responseObject = firstPresent(responseMap, "responseObject", "data", "result");
            if (responseObject instanceof List<?>) {
                return responseObject;
            }
            if (responseObject instanceof Map<?, ?> responseObjectMap) {
                Object records = firstPresent(responseObjectMap, "records", "content", "data", "merchants");
                if (records instanceof List<?>) {
                    return records;
                }
            }
            Object records = firstPresent(responseMap, "records", "content", "merchants");
            if (records instanceof List<?>) {
                return records;
            }
        }
        return Collections.emptyList();
    }

    private Object firstPresent(Map<?, ?> source, String... keys) {
        for (String key : keys) {
            if (source.containsKey(key)) {
                return source.get(key);
            }
        }
        return null;
    }

    private List<MerchantDirectoryEntry> toMerchantDirectoryEntries(Object data, ObjectMapper objectMapper) {
        try {
            List<Map<String, Object>> records = objectMapper.convertValue(data, new TypeReference<List<Map<String, Object>>>() {});
            return Optional.ofNullable(records).orElse(Collections.emptyList()).stream()
                .map(this::toMerchantDirectoryEntry)
                .toList();
        } catch (Exception e) {
            log.error("Mapping merchant directory response failed. Raw data: {}", data, e);
            return Collections.emptyList();
        }
    }

    private MerchantDirectoryEntry toMerchantDirectoryEntry(Map<String, Object> record) {
        MerchantDirectoryEntry entry = new MerchantDirectoryEntry();
        entry.setMerchantId(text(record, ReportsConstants.ID, "merchantId", "merchantID"));
        entry.setMid(text(record, "merchantNumber", "mid", "merchantNo", "merchantCode"));
        entry.setMerchantName(text(record, "merchantName"));
        entry.setSubMerchantId(text(record, "subMerchantId"));
        entry.setMerchantVpa(text(record, "merchantVpa"));
        entry.setMccCode(text(record, "mccCode"));
        entry.setMerchantStatus(text(record, "merchantStatus"));
        entry.setTenantId(text(record, "tenantId"));
        entry.setEmail(text(record, "email"));
        entry.setMobileNumber(text(record, "mobileNumber"));
        entry.setOrganizationId(text(record, "organizationId"));
        entry.setStatus(text(record, "status"));
        Object orchestrationEnabled = firstPresent(record, "orchestrationEnabled");
        if (orchestrationEnabled instanceof Boolean value) {
            entry.setOrchestrationEnabled(value);
        } else if (orchestrationEnabled != null) {
            entry.setOrchestrationEnabled(Boolean.valueOf(orchestrationEnabled.toString()));
        }
        return entry;
    }

    private String text(Map<String, Object> source, String... keys) {
        Object value = firstPresent(source, keys);
        return value != null && StringUtils.hasText(value.toString()) ? value.toString() : null;
    }

    private String getProductNameFromSystemConfig(String merchantConfigEndpoint) {
        try {
            SystemConfiguration config = systemConfigurationRepository
                .findByMerchantConfigEndpointActiveNotDeleted(merchantConfigEndpoint).orElse(null);
            if (config != null && StringUtils.hasText(config.getProductName())) {
                return config.getProductName();
            }
        } catch (Exception e) {
            log.error("Failed to fetch productName from SystemConfig: {}", e.getMessage());
        }
        log.warn("productName not resolved - using DEFAULT_PRODUCT");
        return "DEFAULT_PRODUCT";
    }

    private SaveSummary upsertMerchantDirectory(String productName, List<MerchantDirectoryEntry> merchantList) {
        if (!StringUtils.hasText(productName) || merchantList == null || merchantList.isEmpty()) {
            return new SaveSummary(0, merchantList != null ? merchantList.size() : 0);
        }
        Instant now = Instant.now();
        int saved = 0;
        int skipped = 0;
        for (MerchantDirectoryEntry details : merchantList) {
            String mid = normalizeMid(details);
            if (!StringUtils.hasText(mid)) {
                skipped++;
                continue;
            }
            MerchantDirectoryEntry existing = merchantDirectoryRepository.findByProductNameAndMid(productName, mid).orElse(null);
            MerchantDirectoryEntry entry = existing != null ? existing : new MerchantDirectoryEntry();
            entry.setProductName(productName);
            entry.setMerchantId(details.getMerchantId());
            entry.setMid(mid);
            entry.setMerchantName(details.getMerchantName());
            entry.setSubMerchantId(details.getSubMerchantId());
            entry.setMerchantVpa(details.getMerchantVpa());
            entry.setMccCode(details.getMccCode());
            entry.setMerchantStatus(details.getMerchantStatus());
            entry.setOrchestrationEnabled(details.getOrchestrationEnabled());
            entry.setTenantId(details.getTenantId());
            entry.setEmail(details.getEmail());
            entry.setMobileNumber(details.getMobileNumber());
            entry.setOrganizationId(details.getOrganizationId());
            entry.setStatus(StringUtils.hasText(details.getMerchantStatus())
                ? details.getMerchantStatus()
                : details.getStatus());
            entry.setUpdatedAt(now);
            if (existing == null) {
                merchantDirectoryRepository.save(entry);
            } else {
                merchantDirectoryRepository.update(entry);
            }
            saved++;
        }
        return new SaveSummary(saved, skipped);
    }

    private String normalizeMid(MerchantDirectoryEntry details) {
        if (details == null) {
            return null;
        }
        if (StringUtils.hasText(details.getMid())) {
            return details.getMid();
        }
        return details.getMerchantId();
    }

    private record SaveSummary(int saved, int skipped) {
    }
}
