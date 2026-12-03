package com.railcab.reports.setup.merchant.service;

import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.setup.merchant.model.MerchantDirectoryEntry;

import java.util.List;
import java.util.Map;

public interface MerchantService {

    /**
     * Retrieves a merchant directory entry by id, merchantId, or mid.
     */
    MerchantDirectoryEntry getMerchantDirectoryEntry(CommonRequestObject requestObj);

    /**
     * Fetch all merchant IDs
     */
    List<String> getAllMerchantIds();

    public List<String> getAllMerchantIds(String productName);

    /**
     * Fetch merchant directory entries from the scalable flat merchant collection.
     */
    List<MerchantDirectoryEntry> getMerchantDirectory(CommonRequestObject requestObj);
    

    Object getMerchantDetails(Map<String, Object> requestPayload);
}
