package com.railcab.reports.generation.storage.file;

import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;

import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;

/**
 * Service interface for handling file storage operations across the reporting
 * module and other components that rely on uploaded files.
 *
 * <p>
 * This service abstracts away the underlying storage mechanism (local
 * filesystem, S3, cloud storage, etc.) and provides a uniform API for:
 * </p>
 *
 * <ul>
 * <li>Uploading and storing files with metadata</li>
 * <li>Securely downloading files based on access permissions</li>
 * <li>Loading files as Spring {@link org.springframework.core.io.Resource}
 * objects</li>
 * <li>Retrieving paginated file metadata</li>
 * <li>Converting stored files into {@link MultipartFile} instances when
 * required</li>
 * </ul>
 *
 * <p>
 * Implementations should enforce validation, sanitization, access control, and
 * safe file path resolution to prevent vulnerabilities such as directory
 * traversal or unauthorized access.
 * </p>
 */
public interface FileStorageService {

	/**
	 * Stores an uploaded file and persists associated metadata. The storage
	 * mechanism (filesystem, S3, etc.) is handled internally.
	 *
	 * @param request metadata wrapper containing additional attributes such as
	 *                product name, module, description, uploadedBy, etc.
	 * @param file    the multipart file being uploaded
	 * @return {@link FileUploadMetadata} containing the stored filename, location,
	 *         size, file type, upload timestamp, and other metadata
	 */
	FileUploadMetadata storeFile(CommonRequestObject request, MultipartFile file);

	/**
	 * Downloads a file if the caller has permission to access it. Implementations
	 * should enforce security rules, access control, and prevent access to
	 * restricted or unauthorized files.
	 *
	 * @param fileName the name of the file to be downloaded
	 * @return a {@link Resource} for streaming the file content
	 */
	Resource downloadFileIfAllowed(String fileName);

	/**
	 * Loads a file from the storage location as a Spring {@link Resource}. No
	 * access-control validation is performed here; this method is purely for
	 * internal consumption.
	 *
	 * @param fileName the file name to load
	 * @return the file as a {@link Resource}
	 */
	Resource loadFileAsResource(String fileName);

	/**
	 * Retrieves paginated metadata of all uploaded files. Useful for administrative
	 * listings, audit logs, or UI tables.
	 *
	 * @param pageable pagination configuration including page size and sort order
	 * @return a paginated list of {@link FileUploadMetadata}
	 */
	Page<FileUploadMetadata> getAllReportMetadata(Pageable pageable);

	/**
	 * Loads a stored file and converts it into a Spring {@link MultipartFile}.
	 * Useful for workflows that need to re-upload or process stored files as if
	 * they were newly uploaded by a user.
	 *
	 * @param fileName the target file to convert
	 * @return a {@link MultipartFile} representation of the file
	 */
	MultipartFile loadFileAsMultipartFile(String fileName);

	/**
	 * Converts a {@link Resource} into a {@link MultipartFile}. This is helpful
	 * when a downstream service requires a multipart input.
	 *
	 * @param resource the resource to convert
	 * @return a {@link MultipartFile} created from the resource content
	 * @throws Exception if stream reading or multipart creation fails
	 */
	MultipartFile resourceToMultipartFile(Resource resource) throws Exception;
}
