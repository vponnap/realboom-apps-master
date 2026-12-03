package com.railcab.reports.generation.job;

import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import org.springframework.http.ResponseEntity;

public interface ReportJobCommandService {

    ResponseEntity<CommonResponseObject> enqueueReportJob(CommonRequestObject reqObj);
}
