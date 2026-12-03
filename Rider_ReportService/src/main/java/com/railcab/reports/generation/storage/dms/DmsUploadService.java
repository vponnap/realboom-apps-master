package com.railcab.reports.generation.storage.dms;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;
import org.springframework.web.multipart.MultipartFile;

public interface DmsUploadService {

    CommonResponseObject uploadFile(MultipartFile file, String productName, String fileName);

    String generateSHA512(MultipartFile file) throws Exception;

    FileUploadMetadata fromDmsResponse(JsonNode responseObject, String productName);

}
