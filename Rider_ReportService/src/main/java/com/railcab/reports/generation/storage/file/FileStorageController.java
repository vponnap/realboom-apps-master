package com.railcab.reports.generation.storage.file;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.exceptions.ExternalSystemException;
import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;
import com.railcab.reports.generation.storage.dms.DmsUploadService;
import com.railcab.reports.generation.storage.file.FileStorageService;
import com.railcab.reports.generation.storage.s3.S3Service;
import com.railcab.reports.util.web.ApiResponseHelper;
import com.railcab.reports.util.web.RequestMapperUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

/**
 * REST controller responsible for handling file upload, download, and metadata
 * retrieval operations in the Reports module.
 * <p>
 * This controller exposes APIs to:
 * </p>
 * <ul>
 * <li>Upload files with associated product/module information</li>
 * <li>Download files when permitted by the service layer</li>
 * <li>Retrieve paginated file metadata for reporting and audit purposes</li>
 * </ul>
 * <p>
 * All responses are wrapped in a standardized {@link CommonResponseObject} to
 * ensure consistent client communication across the platform.
 * </p>
 */
@RestController
@RequestMapping(ReportsConstants.API_FILES)
@Slf4j
@RequiredArgsConstructor
public class FileStorageController {

	private final FileStorageService fileStorageService;
	private final S3Service s3Service;
	private final DmsUploadService dmsUploadService;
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

	/**
	 * Uploads a file to the configured storage location.
	 * <p>
	 * Validates:
	 * </p>
	 * <ul>
	 * <li>Presence of product/module name</li>
	 * <li>Presence and non-emptiness of the file</li>
	 * </ul>
	 * <p>
	 * Delegates storage to
	 * {@link FileStorageService#storeFile(CommonRequestObject, MultipartFile)},
	 * which handles metadata persistence and physical file persistence.
	 * </p>
	 *
	 * @param file       the file to upload (multipart)
	 * @param productName the product/module name used to categorize the file
	 * @return response containing upload status and metadata
	 */
	@PostMapping(ReportsConstants.PATH_UPLOAD)
	public ResponseEntity<CommonResponseObject> uploadFile(
			@RequestParam(value = ReportsConstants.PARAM_FILE, required = false) MultipartFile file,
			@RequestParam(value = ReportsConstants.PRODUCT_NAME, required = false) String productName) {
		if (productName == null || productName.isBlank()) {
			throw new IllegalArgumentException(ReportsConstants.PRODUCT_NAME_NULL_OR_EMPTY);
		}
		if (file == null || file.isEmpty()) {
			throw new IllegalArgumentException(ReportsConstants.FILE_NULL_OR_EMPTY);
		}
		CommonRequestObject request = CommonRequestObject.buildRequest(true, ReportsConstants.UPLOADING_FILE_MSG,
				Map.of(ReportsConstants.PRODUCT_NAME, productName, ReportsConstants.PARAM_FILE_NAME,
						file.getOriginalFilename()));
//		FileUploadMetadata metadata = fileStorageService.storeFile(request, file);
//		FileUploadMetadata metadata = s3Service.storeMultipartFiletoS3(request, file, bucketName, bucketPath, region,
//				accessKey, secretKey);
		CommonResponseObject response = dmsUploadService.uploadFile(file, productName, file.getName());
		if (!response.isSuccess()) {
			log.info("if........{]",response);
			throw new ExternalSystemException(response.getMessage());
		}
		log.info("File '{}' uploaded successfully for product '{}'", file.getOriginalFilename(), productName);
		return ApiResponseHelper.ok(ReportsConstants.FILE_UPLOAD_SUCCESS + productName, response.getResponseObject());
	}

	/**
	 * Downloads a file if the request is valid and access is allowed.
	 * <p>
	 * The request body must include:
	 * </p>
	 * <ul>
	 * <li><b>fileName</b> â€“ the name of the file to be downloaded</li>
	 * </ul>
	 * <p>
	 * Delegates download validation and file access checks to
	 * {@link FileStorageService#downloadFileIfAllowed(String)}.
	 * </p>
	 *
	 * @param requestObj wrapper containing the filename request
	 * @return response containing the file resource or an error message
	 */
	@PostMapping(ReportsConstants.PATH_DOWNLOAD)
	public ResponseEntity<Resource> downloadFile(@RequestBody CommonRequestObject requestObj) {
		if (requestObj == null || requestObj.getRequestObject() == null) {
			throw new IllegalArgumentException(ReportsConstants.REQUEST_BODY_NULL);
		}
		Map<String, String> requestMap = RequestMapperUtil.map(requestObj, Map.class);
		String fileName = requestMap.get(ReportsConstants.PARAM_FILE_NAME);
		if (fileName == null || fileName.isBlank()) {
			throw new IllegalArgumentException(ReportsConstants.FILE_NAME_REQUIRED);
		}
		Resource resource = fileStorageService.downloadFileIfAllowed(fileName);
		// Service must throw ResourceNotFoundException if missing
		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION,
						ReportsConstants.CONTENT_DISPOSITION_PREFIX + resource.getFilename() + ReportsConstants.DOUBLE_QUOTE)
				.contentType(MediaType.APPLICATION_OCTET_STREAM).body(resource);
	}

	/**
	 * Retrieves all saved file metadata with pagination.
	 * <p>
	 * Metadata includes details such as:
	 * </p>
	 * <ul>
	 * <li>File name</li>
	 * <li>Product/module name</li>
	 * <li>Upload timestamp</li>
	 * <li>Uploaded by</li>
	 * </ul>
	 * <p>
	 * Delegates pagination retrieval to
	 * {@link FileStorageService#getAllReportMetadata(Pageable)}.
	 * </p>
	 *
	 * @param request contains pagination parameters (page, size)
	 * @return paginated list of file upload metadata
	 */
	@PostMapping(ReportsConstants.PATH_GET_ALL)
	public ResponseEntity<CommonResponseObject> getAll(@RequestBody CommonRequestObject request) {
		if (request == null) {
			throw new IllegalArgumentException(ReportsConstants.INVALID_REQUEST);
		}
		int page = (request.getPage() != null && request.getPage() >= 0) ? request.getPage()
				: ReportsConstants.DEFAULT_PAGE;
		int size = (request.getSize() != null && request.getSize() > 0)
				? Math.min(request.getSize(), ReportsConstants.MAX_SIZE)
				: ReportsConstants.DEFAULT_SIZE;
		Pageable pageable = PageRequest.of(page, size);
		Page<FileUploadMetadata> configsPage = fileStorageService.getAllReportMetadata(pageable);
		return ApiResponseHelper.ok(ReportsConstants.ALL_REPORTS_FETCH_SUCCESS, configsPage);
	}

}
