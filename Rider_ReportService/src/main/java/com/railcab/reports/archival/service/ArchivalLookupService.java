package com.railcab.reports.archival.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.archival.dto.ArchivalRetrieveResponse;
import com.railcab.reports.archival.model.ArchivalTier;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ArchivalLookupService {

    private final ArchivalRetrievalService archivalRetrievalService;
    private final ArchivalCorrectionService archivalCorrectionService;
    private final ObjectMapper objectMapper;

    public <T> T findByIdWithFallback(String collectionName, String id, Class<T> targetClass) {
        ArchivalRetrieveResponse response = archivalRetrievalService.retrieveById(collectionName, id);
        if (response == null || response.getTier() == ArchivalTier.NOT_FOUND || response.getDocument() == null) {
            return null;
        }

        Document document = objectMapper.convertValue(response.getDocument(), Document.class);
        Document corrected = archivalCorrectionService.applyLatestCorrection(collectionName, id, document);

        return objectMapper.convertValue(corrected, targetClass);
    }
}
