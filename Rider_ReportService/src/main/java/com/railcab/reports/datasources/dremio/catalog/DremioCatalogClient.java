package com.railcab.reports.datasources.dremio.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.reports.constants.ReportsConstants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.*;

@Slf4j
@Component
public class DremioCatalogClient {

    private final RestTemplate restTemplate = new RestTemplate();

    @SuppressWarnings("unchecked")
    public List<String> getFolders(String baseUrl, String token, String catlogName, String source) {
//		String url = baseUrl + ReportsConstants.DREMIO_CATALOG_BY_PATH +catlogName + ReportsConstants.FOLDER + source;
        String url = baseUrl + ReportsConstants.DREMIO_CATALOG_BY_PATH + catlogName + "/" + source;
        log.info(ReportsConstants.LOG_DREMIO_FETCH_FOLDERS, url);
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Void> entity = new HttpEntity<>(headers);
        ResponseEntity<Map> response = restTemplate.exchange(url, HttpMethod.GET, entity, Map.class);
        Map<String, Object> body = response.getBody();
        if (body == null) {
            log.error(ReportsConstants.LOG_DREMIO_BODY_NULL);
            return Collections.emptyList();
        }
        Object childrenObj = body.get(ReportsConstants.DREMIO_KEY_CHILDREN);
        if (!(childrenObj instanceof List<?> childrenList)) {
            log.error(ReportsConstants.LOG_DREMIO_CHILDREN_INVALID, body);
            return Collections.emptyList();
        }
        List<Map<String, Object>> children = (List<Map<String, Object>>) childrenList;
        log.info("childrens....{}", children);
        log.info(ReportsConstants.LOG_DREMIO_CHILDREN_COUNT, children.size());
        List<String> folders = new ArrayList<>();
        for (Map<String, Object> child : children) {
            String type = Objects.toString(child.get(ReportsConstants.DREMIO_KEY_TYPE), null);
            String containerType = Objects.toString(child.get(ReportsConstants.DREMIO_KEY_CONTAINER_TYPE), null);
            boolean isFolder = ReportsConstants.DREMIO_TYPE_CONTAINER.equalsIgnoreCase(type) && ReportsConstants.DREMIO_CONTAINER_FOLDER.equalsIgnoreCase(containerType);
            boolean isDataset = "DATASET".equalsIgnoreCase(type);
            // Include both FOLDER and DATASET
            if (!isFolder && !isDataset) {
                continue;
            }
            Object pathObj = child.get(ReportsConstants.DREMIO_KEY_PATH);
            if (!(pathObj instanceof List<?> pathList) || pathList.isEmpty()) {
                log.warn(ReportsConstants.LOG_DREMIO_FOLDER_NO_PATH, child);
                continue;
            }
            Object last = pathList.get(pathList.size() - 1);
            if (last == null) {
                log.warn(ReportsConstants.LOG_DREMIO_FOLDER_LAST_NULL, child);
                continue;
            }
            String name = last.toString();
            folders.add(name);
        }
        log.info(ReportsConstants.LOG_DREMIO_FOLDERS_SUCCESS, source, folders.size());
        return folders;
    }

	public List<String> fetchDatasetColumnsWithoutQuery(String dremioBaseUrl, String dremioToken,String catalogName, String source,
			String folder) {
		log.info(ReportsConstants.LOG_DREMIO_FETCH_COLUMNS, source, folder);
		RestTemplate restTemplate = new RestTemplate();
		HttpHeaders headers = new HttpHeaders();
		headers.setBearerAuth(dremioToken);
		headers.setAccept(List.of(MediaType.APPLICATION_JSON));
		HttpEntity<Void> entity = new HttpEntity<>(headers);
		try {
			// STEP 1: Resolve Dataset ID

//     		String byPathUrl = String.format("%s/api/v3/catalog/by-path/%s/%s/%s", dremioBaseUrl, source, folder);
			String byPathUrl = String.format("%s/api/v3/catalog/by-path/%s/%s/%s", dremioBaseUrl, catalogName, source, folder);
			log.debug(ReportsConstants.LOG_DREMIO_RESOLVE_DATASET_ID, byPathUrl);
			ResponseEntity<JsonNode> byPathResponse = restTemplate.exchange(byPathUrl, HttpMethod.GET, entity,
					JsonNode.class);
			if (!byPathResponse.getStatusCode().is2xxSuccessful() || byPathResponse.getBody() == null
					|| byPathResponse.getBody().get(ReportsConstants.DREMIO_KEY_ID) == null) {
				throw new IllegalStateException(ReportsConstants.ERR_DREMIO_DATASET_ID_RESOLVE);
			}
			String datasetId = byPathResponse.getBody().get(ReportsConstants.DREMIO_KEY_ID).asText();
			log.info(ReportsConstants.LOG_DREMIO_DATASET_ID_RESOLVED, datasetId);
			// STEP 2: Fetch Dataset Metadata
			String metaUrl = dremioBaseUrl + ReportsConstants.DREMIO_CATALOG_BY_PATH + catalogName+'/'+ source +'/'+folder;
            log.info("metaUrl.....{}",metaUrl);
			log.debug(ReportsConstants.LOG_DREMIO_FETCH_METADATA, metaUrl);
			ResponseEntity<JsonNode> metaResponse = restTemplate.exchange(metaUrl, HttpMethod.GET, entity,
					JsonNode.class);
			JsonNode body = metaResponse.getBody();
			if (!metaResponse.getStatusCode().is2xxSuccessful() || body == null) {
				throw new IllegalStateException(ReportsConstants.ERR_DREMIO_METADATA_FETCH);
			}
			// STEP 3: Resolve Fields (PHYSICAL vs VIRTUAL)
			JsonNode fieldsNode;
			if (body.has(ReportsConstants.DREMIO_KEY_FIELDS) && body.get(ReportsConstants.DREMIO_KEY_FIELDS).isArray()) {
				// PHYSICAL_DATASET
				fieldsNode = body.get(ReportsConstants.DREMIO_KEY_FIELDS);
				log.debug(ReportsConstants.LOG_DREMIO_SCHEMA_PHYSICAL);
			} else if (body.path(ReportsConstants.DREMIO_KEY_SCHEMA).has(ReportsConstants.DREMIO_KEY_FIELDS)) {
				// VIRTUAL_DATASET
				fieldsNode = body.path(ReportsConstants.DREMIO_KEY_SCHEMA).path(ReportsConstants.DREMIO_KEY_FIELDS);
				log.debug(ReportsConstants.LOG_DREMIO_SCHEMA_VIRTUAL);
			} else {
				log.error(ReportsConstants.LOG_DREMIO_SCHEMA_MISSING, body);
				throw new IllegalStateException(ReportsConstants.ERR_DREMIO_SCHEMA_FIELDS_MISSING);
			}
			// STEP 4: Extract Column Names
			List<String> columns = new ArrayList<>();
			for (JsonNode field : fieldsNode) {
				if (field.hasNonNull(ReportsConstants.DREMIO_KEY_NAME)) {
					String columnName = field.get(ReportsConstants.DREMIO_KEY_NAME).asText();
					columnName = columnName.replaceAll("_+", "_");
					columns.add(columnName);
				}
			}
			log.info(ReportsConstants.LOG_DREMIO_COLUMNS_SUCCESS, source, folder, columns.size());
			log.debug(ReportsConstants.LOG_DREMIO_COLUMN_LIST, columns);
			return columns;
		} catch (Exception ex) {
			log.error(ReportsConstants.LOG_DREMIO_COLUMNS_ERROR, source, folder, ex);
			throw new RuntimeException(ReportsConstants.ERR_DREMIO_COLUMNS_ERROR_PREFIX + source + "." + folder + "."
					+  ex);
		}
	}
}
