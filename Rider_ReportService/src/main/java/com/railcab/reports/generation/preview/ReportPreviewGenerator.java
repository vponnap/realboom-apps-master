package com.railcab.reports.generation.preview;

import com.railcab.reports.dto.CommonRequestObject;
import org.springframework.http.ResponseEntity;

public interface ReportPreviewGenerator {

    ResponseEntity<?> triggerPreviewReport(CommonRequestObject reqObj);
}
