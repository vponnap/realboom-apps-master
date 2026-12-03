package com.railcab.reports.generation.download;

import com.railcab.reports.dto.CommonRequestObject;
import org.springframework.http.ResponseEntity;

public interface ReportDownloadUseCaseService {

    ResponseEntity<?> downloadReport(CommonRequestObject reqobj);

    ResponseEntity<?> previewS3Report(CommonRequestObject reqobj);
}
