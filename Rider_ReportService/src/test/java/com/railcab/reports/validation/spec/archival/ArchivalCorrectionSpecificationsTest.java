package com.railcab.reports.validation.spec.archival;

import com.railcab.reports.archival.dto.ArchivalCorrectionRequest;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ArchivalCorrectionSpecificationsTest {

    @Test
    void shouldRejectMissingCollectionName() {
        ArchivalCorrectionCollectionSpecification spec = new ArchivalCorrectionCollectionSpecification();
        ArchivalCorrectionRequest req = new ArchivalCorrectionRequest();
        req.setId("123");
        req.setCorrectedFields(Map.of("name", "value"));
        assertTrue(spec.validate(req).isPresent());
    }

    @Test
    void shouldRejectMissingDocumentId() {
        ArchivalCorrectionIdSpecification spec = new ArchivalCorrectionIdSpecification();
        ArchivalCorrectionRequest req = new ArchivalCorrectionRequest();
        req.setCollectionName("C101");
        req.setCorrectedFields(Map.of("name", "value"));
        assertTrue(spec.validate(req).isPresent());
    }

    @Test
    void shouldRejectIdInCorrectedFields() {
        ArchivalCorrectionFieldsSpecification spec = new ArchivalCorrectionFieldsSpecification();
        ArchivalCorrectionRequest req = new ArchivalCorrectionRequest();
        req.setCollectionName("C101");
        req.setId("123");
        req.setCorrectedFields(Map.of("id", "new-id"));
        assertTrue(spec.validate(req).isPresent());
    }

    @Test
    void shouldAcceptValidCorrectionRequestFields() {
        ArchivalCorrectionFieldsSpecification spec = new ArchivalCorrectionFieldsSpecification();
        ArchivalCorrectionRequest req = new ArchivalCorrectionRequest();
        req.setCollectionName("C101");
        req.setId("123");
        req.setCorrectedFields(Map.of("description", "updated"));
        assertTrue(spec.validate(req).isEmpty());
    }
}
