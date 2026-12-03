package com.railcab.reports.generation.job;

import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import org.springframework.http.ResponseEntity;

public interface ReportJobQueryService {

    ResponseEntity<?> getReportJobStatus(CommonRequestObject commonRequest);

    ResponseEntity<?> cancelReportJob(CommonRequestObject commonRequest);

    ResponseEntity<?> requeueReportJob(CommonRequestObject commonRequest);

    ResponseEntity<CommonResponseObject> getById(CommonRequestObject commonRequest);

    ResponseEntity<?> download(String jobId);
}
