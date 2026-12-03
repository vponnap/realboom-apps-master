package com.railcab.reports.archival.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.railcab.reports.archival.config.ArchivalProperties;
import com.railcab.reports.archival.dto.ArchivalCorrectionResponse;
import com.railcab.reports.archival.dto.ArchivalRetrieveResponse;
import com.railcab.reports.archival.dto.ArchivalSearchResponse;
import com.railcab.reports.archival.model.ArchivalExecutionResult;
import com.railcab.reports.archival.service.ArchivalCorrectionService;
import com.railcab.reports.archival.service.ArchivalRetrievalService;
import com.railcab.reports.archival.service.ArchivalSearchService;
import com.railcab.reports.archival.service.MongoArchivalService;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.testsupport.TestAuth;

class ArchivalControllerTest {

    private MongoArchivalService archival;
    private ArchivalRetrievalService retrieval;
    private ArchivalCorrectionService corrections;
    private ArchivalSearchService search;
    private ArchivalController controller;

    @BeforeEach
    void setUp() {
        archival = mock(MongoArchivalService.class);
        retrieval = mock(ArchivalRetrievalService.class);
        corrections = mock(ArchivalCorrectionService.class);
        search = mock(ArchivalSearchService.class);
        controller = new ArchivalController(archival, retrieval, corrections, search, mock(ArchivalProperties.class));
    }

    @AfterEach
    void tearDown() {
        TestAuth.clear();
    }

    private static CommonRequestObject request(Object body) {
        return CommonRequestObject.buildRequest(true, null, body);
    }

    @Test
    void runPolicyAndSearchDelegate() {
        when(archival.runArchivalNow()).thenReturn(mock(ArchivalExecutionResult.class));
        when(search.search(any())).thenReturn(new ArchivalSearchResponse());

        assertThat(controller.runArchivalNow().getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(controller.getPolicy().getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(controller.search(request(Map.of("searchField", "x"))).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void retrievalAndHistoryRequireACollectionAndAnId() {
        when(retrieval.retrieveById("c", "1")).thenReturn(new ArchivalRetrieveResponse());
        Map<String, Object> valid = Map.of("collectionName", "c", "id", "1");

        assertThat(controller.retrieve(request(valid)).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(controller.getCorrectionHistory(request(valid)).getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(corrections).getCorrectionHistory("c", "1");
        for (Map<String, Object> bad : java.util.List.of(Map.<String, Object>of("id", "1"),
                Map.<String, Object>of("collectionName", " ", "id", "1"), Map.<String, Object>of("collectionName", "c"),
                Map.<String, Object>of("collectionName", "c", "id", " "))) {
            assertThatThrownBy(() -> controller.retrieve(request(bad))).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> controller.getCorrectionHistory(request(bad)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void correctionsAreAttributedToTheSignedInUserOrTheSystem() {
        when(corrections.createCorrection(any(), any())).thenReturn(new ArchivalCorrectionResponse());
        Map<String, Object> body = Map.of("collectionName", "c", "id", "1");

        controller.createCorrection(request(body));
        verify(corrections).createCorrection(any(), eq("SYSTEM"));

        TestAuth.login("alice", "t1");
        controller.createCorrection(request(body));
        verify(corrections).createCorrection(any(), eq("alice"));
    }
}
