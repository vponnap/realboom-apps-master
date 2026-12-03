package com.railcab.reports.generation.storage.file;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.constants.EnumHelper.FileStatusEnum;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.storage.file.repository.FileUploadMetadataRepository;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CustomMultipartFile;
import com.railcab.reports.exceptions.DatabaseException;
import com.railcab.reports.exceptions.InvalidDataException;
import com.railcab.reports.exceptions.ResourceNotFoundException;
import com.railcab.reports.exceptions.ServiceOperationException;
import com.railcab.reports.generation.storage.exception.FileStorageException;
import com.railcab.reports.generation.storage.exception.InvalidFileFormatException;
import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;
import com.railcab.reports.generation.storage.file.FileStorageService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.time.Duration;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatusCode;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import java.io.InputStream;

@Slf4j
@Service
@Lazy
@Transactional(readOnly = true)
public class FileStorageServiceImpl implements FileStorageService {

	@Value(ReportsConstants.PROP_INTERNAL_ALLOWED_PATHS)
	private String trustedPaths;
	private final WebClient dmsWebClient;
	private final String dmsBaseUrl;

	public FileStorageServiceImpl(@Value(ReportsConstants.PROP_FILE_UPLOAD_DIR) String uploadDir,WebClient.Builder webClientBuilder, @Value("${dms.base-url}") String dmsBaseUrl,
								  FileUploadMetadataRepository fileUploadMetadataRepository) {
		int size = 20 * 1024 * 1024;
		ExchangeStrategies strategies = ExchangeStrategies.builder().codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(size)).build();
		this.dmsWebClient = webClientBuilder.baseUrl(dmsBaseUrl).exchangeStrategies(strategies).build();
		this.dmsBaseUrl = dmsBaseUrl;
		this.fileUploadMetadataRepository = fileUploadMetadataRepository;
	}


	private final FileUploadMetadataRepository fileUploadMetadataRepository;

//	@Autowired
//	FileStorageServiceImpl(@Value(ReportsConstants.PROP_FILE_UPLOAD_DIR) String uploadDir,
//			ReportsMongoTemplate<FileUploadMetadata> fileuploadmetadataMongoTemplate) {
//
//		this.fileuploadmetadataMongoTemplate = fileuploadmetadataMongoTemplate;
//	}

	@Transactional
	public FileUploadMetadata storeFile(CommonRequestObject request, MultipartFile file) {
		// ---------- 1. Validate request ----------
		if (request == null || request.getRequestObject() == null) {
			throw new IllegalArgumentException(ReportsConstants.REQUEST_OBJECT_NULL);
		}
		if (file == null || file.isEmpty()) {
			throw new InvalidFileFormatException(ReportsConstants.FILE_NULL_OR_EMPTY);
		}
		// ---------- 2. Extract product name safely ----------
		Map<String, Object> reqMap;
		try {
			reqMap = new ObjectMapper().convertValue(request.getRequestObject(),
					new TypeReference<Map<String, Object>>() {
					});
		} catch (IllegalArgumentException ex) {
			throw new InvalidDataException(ReportsConstants.INVALID_REQUEST_PAYLOAD);
		}
		String productName = (String) reqMap.get(ReportsConstants.PRODUCT_NAME);
		if (productName == null || productName.isBlank()) {
			throw new InvalidDataException(ReportsConstants.PRODUCT_NAME_MISSING);
		}
		// ---------- 3. Clean & validate file name ----------
		String fileName = StringUtils.cleanPath(file.getOriginalFilename());
		log.info(ReportsConstants.LOG_FILE_STORE, fileName, productName);
		if (fileName.contains(ReportsConstants.DOT_DOT)) {
			throw new InvalidFileFormatException(ReportsConstants.INVALID_FILE_PATH + fileName);
		}
		// ---------- 4. Store file ----------
		Path targetLocation = null;
		try {
			Files.copy(file.getInputStream(), targetLocation, StandardCopyOption.REPLACE_EXISTING);
			log.info(ReportsConstants.LOG_FILE_SAVED, targetLocation);
		} catch (IOException ex) {
			throw new FileStorageException(ReportsConstants.FILE_STORE_FAILED + fileName, ex);
		}
		// ---------- 5. Persist metadata ----------
		try {
			FileUploadMetadata metadata = new FileUploadMetadata();
			metadata.setProductName(productName);
			metadata.setFileName(fileName);
			metadata.setFilePath(targetLocation.toString());
			metadata.setFileStatus(FileStatusEnum.UPLOADED);

			Date now = new Date();
			metadata.setFileUploadedDate(new SimpleDateFormat(ReportsConstants.DATE_FORMAT).format(now));
			metadata.setFileUploadedTime(new SimpleDateFormat(ReportsConstants.TIME_FORMAT).format(now));
			return fileUploadMetadataRepository.save(metadata);
		} catch (org.springframework.dao.DataAccessException ex) {
			throw new DatabaseException(ReportsConstants.METADATA_SAVE_FAILED + fileName, ex);
		} catch (Exception ex) {
			throw new ServiceOperationException(ReportsConstants.UNEXPECTED_STORE_ERROR + fileName, ex);
		}
	}

	public Resource downloadFileIfAllowed(String fileName) {
		// ---------- 1. Validate input ----------
		if (fileName == null || fileName.isBlank()) {
			throw new IllegalArgumentException(ReportsConstants.FILE_NAME_REQUIRED);
		}
		// ---------- 2. Fetch metadata ----------
		FileUploadMetadata metadata;
		try {
			metadata = fileUploadMetadataRepository.findByFileName(fileName).orElse(null);
		} catch (org.springframework.dao.DataAccessException ex) {
			throw new DatabaseException(ReportsConstants.METADATA_FETCH_FAILED + fileName, ex);
		}
		// ---------- 3. Metadata not found ----------
		if (metadata == null) {
			throw new ResourceNotFoundException(ReportsConstants.METADATA_NOT_FOUND + fileName);
		}
		// ---------- 4. Business rule validation ----------
		if (FileStatusEnum.UPLOADED.equals(metadata.getFileStatus())) {
			throw new AccessDeniedException(ReportsConstants.FILE_NOT_READY);
		}
		// ---------- 5. Load resource ----------
		try {
			Resource resource = loadFileAsResource(fileName);
			if (resource == null || !resource.exists()) {
				throw new ResourceNotFoundException(ReportsConstants.FILE_NOT_FOUND_ON_STORAGE + fileName);
			}
			return resource;
		} catch (ResourceNotFoundException ex) {
			throw ex;
		} catch (Exception ex) {
			throw new FileStorageException(ReportsConstants.UNEXPECTED_LOAD_ERROR + fileName, ex);
		}
	}

//	public Resource loadFileAsResource(String fileName) {
//		if (fileName == null || fileName.isBlank()) {
//			throw new IllegalArgumentException(ReportsConstants.FILE_NAME_REQUIRED);
//		}
//		try {
//			// Ã°Å¸â€Â¹ Normalize requested path
//			Path filePath = Paths.get(fileName).toAbsolutePath().normalize();
//			// Ã°Å¸â€Â¹ Check if file is inside upload directory
//			boolean isUploadFile = false;

	/// /			boolean isUploadFile = filePath.startsWith(this.fileStorageLocation);
//			// Ã°Å¸â€Â¹ Check if file is inside trusted internal paths
//			boolean isTrustedFile = Arrays.stream(trustedPaths.split(",")).map(String::trim).filter(s -> !s.isEmpty())
//					.map(p -> Paths.get(p).toAbsolutePath().normalize()).anyMatch(base -> filePath.startsWith(base));
//			// Ã°Å¸â€â€™ Enforce access control
//			if (!isUploadFile && !isTrustedFile) {
//				throw new AccessDeniedException(ReportsConstants.INVALID_FILE_PATH_ACCESS + filePath);
//			}
//			// Ã°Å¸â€Â¹ Load resource
//			Resource resource = new UrlResource(filePath.toUri());
//			if (!resource.exists() || !resource.isReadable()) {
//				throw new ResourceNotFoundException(ReportsConstants.FILE_NOT_READABLE + filePath);
//			}
//			return resource;
//		} catch (MalformedURLException ex) {
//			throw new FileStorageException(ReportsConstants.INVALID_FILE_PATH_LOADING + fileName, ex);
//		} catch (ResourceNotFoundException | AccessDeniedException ex) {
//			throw ex;
//		} catch (SecurityException ex) {
//			throw new AccessDeniedException(ReportsConstants.ACCESS_DENIED_LOADING + fileName);
//		} catch (Exception ex) {
//			throw new FileStorageException(ReportsConstants.UNEXPECTED_LOAD_ERROR + fileName, ex);
//		}
//	}
	public Resource loadFileAsResource(String fileName) {
		if (fileName == null || fileName.isBlank()) {
			throw new IllegalArgumentException(ReportsConstants.FILE_NAME_REQUIRED);
		}
		try {
			if (fileName.contains("..") || fileName.contains("/") || fileName.contains("\\")) {
				throw new AccessDeniedException(ReportsConstants.INVALID_FILE_PATH_ACCESS + fileName);
			}
			Flux<DataBuffer> dataBufferFlux = dmsWebClient.get().uri("/api/file/download/{fileName}", fileName).accept(MediaType.APPLICATION_OCTET_STREAM).retrieve().onStatus(HttpStatusCode::isError, response -> response.bodyToMono(String.class).flatMap(err -> Mono.error(new RuntimeException("DMS download failed: " + err)))).bodyToFlux(DataBuffer.class);
			InputStream inputStream = DataBufferUtils.join(dataBufferFlux).map(DataBuffer::asInputStream).block(Duration.ofSeconds(30));
			if (inputStream == null) {
				throw new ResourceNotFoundException(ReportsConstants.FILE_NOT_READABLE + fileName);
			}
			return new InputStreamResource(inputStream) {
				@Override
				public String getFilename() {
					return fileName;
				}
			};
		} catch (Exception ex) {
			throw new FileStorageException(ReportsConstants.UNEXPECTED_LOAD_ERROR + fileName, ex);
		}
	}


	public Page<FileUploadMetadata> getAllReportMetadata(Pageable pageable) {
		if (pageable == null) {
			throw new IllegalArgumentException(ReportsConstants.REQUEST_OBJECT_NULL);
		}
		try {
			List<FileUploadMetadata> filteredReports = fileUploadMetadataRepository.findAllByCommunicationChannelIn(
					List.of(ReportsConstants.CHANNEL_CLOUD, ReportsConstants.CHANNEL_SFTP));
			int start = (int) pageable.getOffset();
			int end = Math.min((start + pageable.getPageSize()), filteredReports.size());
			List<FileUploadMetadata> pageContent = filteredReports.subList(start, end);
			return new PageImpl<>(pageContent, pageable, filteredReports.size());
		} catch (DataAccessException ex) {
			throw new DatabaseException(ReportsConstants.FETCH_METADATA_FAILED, ex);
		} catch (Exception ex) {
			throw new ServiceOperationException(ReportsConstants.UNEXPECTED_FETCH_METADATA_ERROR, ex);
		}
	}

	public MultipartFile loadFileAsMultipartFile(String fileName) {
		if (fileName == null || fileName.isBlank()) {
			throw new IllegalArgumentException(ReportsConstants.FILE_NAME_REQUIRED);
		}
		try {
			Resource resource = loadFileAsResource(fileName);
			if (resource == null || !resource.exists()) {
				throw new ResourceNotFoundException(ReportsConstants.FILE_NOT_FOUND + fileName);
			}
			return resourceToMultipartFile(resource);
		} catch (ResourceNotFoundException | AccessDeniedException ex) {
			throw ex;
		} catch (IOException ex) {
			throw new FileStorageException(ReportsConstants.IO_ERROR_MULTIPART + fileName, ex);
		} catch (Exception ex) {
			throw new FileStorageException(ReportsConstants.UNEXPECTED_MULTIPART_ERROR + fileName, ex);
		}
	}

	public MultipartFile resourceToMultipartFile(Resource resource) throws IOException {
		byte[] content = resource.getInputStream().readAllBytes();
		return new CustomMultipartFile(content, resource.getFilename(), resource.getFilename(),
				ReportsConstants.APPLICATION_OCTET_STREAM);
	}

	public Resource loadTrustedFile(String absolutePath) {
		try {
			Path path = Paths.get(absolutePath).toAbsolutePath().normalize();

			if (!Files.exists(path) || !Files.isReadable(path)) {
				throw new ResourceNotFoundException(ReportsConstants.ERR_FILE_NOT_READABLE + path);
			}

			return new UrlResource(path.toUri());
		} catch (Exception ex) {
			throw new FileStorageException(ReportsConstants.ERR_FILE_LOAD_TRUSTED + absolutePath, ex);
		}
	}

}
