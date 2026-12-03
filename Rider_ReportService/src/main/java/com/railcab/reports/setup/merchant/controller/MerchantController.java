package com.railcab.reports.setup.merchant.controller;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.setup.merchant.model.MerchantDirectoryEntry;
import com.railcab.reports.setup.merchant.service.MerchantService;
import com.railcab.reports.util.web.ApiResponseHelper;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping(ReportsConstants.API_MERCHANT_DETAILS)
@RequiredArgsConstructor
public class MerchantController {

    private final MerchantService service;

    @PostMapping(ReportsConstants.PATH_INQ)
    public ResponseEntity<CommonResponseObject> getById(
        @RequestBody @Valid CommonRequestObject requestObj) {
        if (requestObj == null || requestObj.getRequestObject() == null) {
            return ApiResponseHelper.badRequest(ReportsConstants.SYSTEM_CONFIG_ID_REQUIRED);
        }
        MerchantDirectoryEntry result = service.getMerchantDirectoryEntry(requestObj);
        if (result == null) {
            return ApiResponseHelper.notFound(ReportsConstants.NO_RECORD_FOUND);
        }
        return ApiResponseHelper.ok(ReportsConstants.SYSTEM_CONFIG_FETCH_SUCCESS, result);
    }

    @PostMapping(ReportsConstants.PATH_GET_ALL)
    public ResponseEntity<CommonResponseObject> getAll(
        @RequestBody(required = false) CommonRequestObject requestObj) {
        if (requestObj == null) {
            return ApiResponseHelper.badRequest(ReportsConstants.INVALID_REQUEST);
        }
        List<MerchantDirectoryEntry> result = service.getMerchantDirectory(requestObj);
        return ApiResponseHelper.ok(ReportsConstants.MERCHANT_LIST_FETCH_SUCCESS, result);
    }

    @PostMapping("/fetch")
    public ResponseEntity<CommonResponseObject> fetchMerchantDetails(
        @RequestBody Map<String, Object> request) {
        log.info("Received request for fetchMerchantDetails");

        Map<String, Object> requestObject = (Map<String, Object>) request.get("requestObject");
        if (requestObject == null) {
            return ApiResponseHelper.badRequest("requestObject is missing");
        }

        Object response = service.getMerchantDetails(request);
        return ApiResponseHelper.ok("Merchant details fetched and saved successfully", response);
    }
}
