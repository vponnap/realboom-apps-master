package com.railcab.train.reportjob;

import com.railcab.train.admin.AdminPaging;
import com.railcab.train.common.CommonRequestMapper;
import com.railcab.train.common.CommonRequestObject;
import com.railcab.train.common.CommonResponseObject;
import com.railcab.train.common.RequestObjectType;
import com.railcab.train.reportjob.dto.ReportJobDownload;
import com.railcab.train.reportjob.dto.ReportJobItem;
import com.railcab.train.reportjob.dto.SubmitReportJobRequest;
import com.railcab.train.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;


/** Async admin reports: submit a job, poll it, list the caller's jobs and download the finished file. */
@RestController
@RequestMapping("/api/v1/train/admin/reports/jobs")
@Tag(name = "Admin train report jobs", description = "Generate the train reports in the background.")
public class ReportJobController {

    private final ReportJobUseCase jobs;
    private final CommonRequestMapper requestMapper;

    /**
     * @param jobs          the report job use case
     * @param requestMapper unwraps and validates request bodies
     */
    public ReportJobController(ReportJobUseCase jobs, CommonRequestMapper requestMapper) {
        this.jobs = jobs;
        this.requestMapper = requestMapper;
    }

    /** Accepts a job; answers 202 with the job to poll. */
    @Operation(summary = "Submit a report job", description = "Request payload is a SubmitReportJobRequest.")
    @RequestObjectType(SubmitReportJobRequest.class)
    @PostMapping
    public ResponseEntity<CommonResponseObject> submit(@Valid @RequestBody CommonRequestObject commonRequest) {
        SubmitReportJobRequest request = requestMapper.requireRequestObject(commonRequest, SubmitReportJobRequest.class);
        ReportJobItem job = jobs.submit(request, CurrentUser.requireId());
        return ResponseEntity.status(HttpStatus.ACCEPTED).location(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(job.id()).toUri())
                .body(CommonResponseObject.success(job));
    }

    /** The caller's jobs, newest first. */
    @Operation(summary = "List my report jobs")
    @GetMapping
    public ResponseEntity<CommonResponseObject> list(@RequestParam(required = false) Integer page,
                                                     @RequestParam(required = false) Integer pageSize) {
        return ResponseEntity.ok(CommonResponseObject.success(jobs.list(CurrentUser.requireId(),
                AdminPaging.page(page), AdminPaging.size(pageSize, ReportJobConstants.DEFAULT_PAGE_SIZE))));
    }

    /** Status of one job. */
    @Operation(summary = "Report job status")
    @GetMapping("/{id}")
    public ResponseEntity<CommonResponseObject> get(@PathVariable long id) {
        return ResponseEntity.ok(CommonResponseObject.success(jobs.get(id, CurrentUser.requireId())));
    }

    /** The finished file. */
    @Operation(summary = "Download a finished report")
    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> download(@PathVariable long id) {
        ReportJobDownload file = jobs.download(id, CurrentUser.requireId());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.fileName() + "\"")
                .body(file.content());
    }
}
