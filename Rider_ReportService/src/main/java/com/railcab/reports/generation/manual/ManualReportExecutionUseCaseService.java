package com.railcab.reports.generation.manual;

import com.railcab.reports.dto.CommonRequestObject;
import org.springframework.http.ResponseEntity;

public interface ManualReportExecutionUseCaseService {

    ResponseEntity<?> triggerReport(CommonRequestObject reqObj);
}
