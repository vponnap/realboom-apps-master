package com.railcab.reports.generation.storage.file;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.storage.file.repository.FileUploadMetadataRepository;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;
import com.railcab.reports.generation.storage.s3.S3Service;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import com.railcab.reports.tenant.TenantContext;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;

import java.util.Map;

/**
 * Uploads the default report logo ({@code images/default-logo.jpg} on the classpath) once, for the organization named in
 * {@code reports.default-logo.tenant-id}. Off by default: the original service shipped a third-party brand logo and
 * uploaded it at every start for the single deployment; here the logo belongs to an organization, so an operator opts in
 * after adding the image and choosing the organization. Without it, generated PDFs simply carry no default logo.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "reports.default-logo.enabled", havingValue = "true")
public class LogoUpload {

    @Value("${reports.default-logo.tenant-id}")
    private String tenantId;

    private final S3Service s3Service;

    @Value("${file.s3.region}")
    private String region;

    @Value("${file.s3.bucket}")
    private String bucketName;

    @Value("${file.s3.access-key}")
    private String accessKey;

    @Value("${file.s3.secret-key}")
    private String secretKey;

    @Value("${file.s3.bucketPath}")
    private String bucketPath;

    private final FileUploadMetadataRepository fileUploadMetadataRepository;

    @Async("reportSchedulerExecutor")
    @EventListener(ApplicationReadyEvent.class)
    public void runAfterReady() {
        TenantContext.runAs(tenantId, this::uploadDefaultLogo);
    }

    private void uploadDefaultLogo() {
        String productName = "DEFAULT";
        try {
            ClassPathResource resource = new ClassPathResource("images/default-logo.jpg");
            String fileName = "default-logo.jpg";
            FileUploadMetadata existing = fileUploadMetadataRepository.findByProductNameAndFileName(productName, fileName).orElse(null);
            if (existing != null) {
                log.info("[LOGO-UPLOAD] Logo already present | product={} | file={} | skipping upload", productName, fileName);
                return;
            }
            try (InputStream is = resource.getInputStream()) {
                MultipartFile multipartFile = new MockMultipartFile("file", "default-logo.jpg", "image/jpeg", is);
                CommonRequestObject request = CommonRequestObject.buildRequest(true, ReportsConstants.UPLOADING_FILE_MSG, Map.of(ReportsConstants.PRODUCT_NAME, productName, ReportsConstants.PARAM_FILE_NAME, multipartFile.getOriginalFilename()));
                FileUploadMetadata metadata = s3Service.storeMultipartFiletoS3(request, multipartFile, bucketName, bucketPath, region, accessKey, secretKey);
                log.info("[LOGO-UPLOAD] Logo is uploaded | product={} | file={} | meta={} | uploaded", productName, fileName,metadata);
            }
        } catch (Exception ex) {
            log.error("[LOGO-UPLOAD] Deferred upload failed", ex);
        }
    }
}
