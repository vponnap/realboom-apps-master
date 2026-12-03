package com.railcab.reports.datasources.dremio.catalog;

import java.util.Map;

import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import com.railcab.reports.constants.ReportsConstants;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class DremioAuthClient {

	private final RestTemplate restTemplate = new RestTemplate();

	public String login(String baseUrl, String username, String password) {

		String url = baseUrl + ReportsConstants.DREMIO_LOGIN_PATH;

		Map<String, String> body = Map.of(ReportsConstants.DREMIO_LOGIN_USER, username,
				ReportsConstants.DREMIO_LOGIN_PASSWORD, password);

		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.APPLICATION_JSON);

		HttpEntity<Map<String, String>> request = new HttpEntity<>(body, headers);

		ResponseEntity<Map> response = restTemplate.postForEntity(url, request, Map.class);

		String token = (String) response.getBody().get(ReportsConstants.DREMIO_TOKEN);

		log.info(ReportsConstants.LOG_DREMIO_LOGIN_SUCCESS);
		return token;
	}
}
