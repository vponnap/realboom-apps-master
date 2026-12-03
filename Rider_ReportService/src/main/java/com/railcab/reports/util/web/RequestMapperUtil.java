package com.railcab.reports.util.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;

public final class RequestMapperUtil {

	private static final ObjectMapper MAPPER = new ObjectMapper().registerModule(new JavaTimeModule())
			.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

	public static <T> T map(CommonRequestObject request, Class<T> targetClass) {
		return MAPPER.convertValue(request.getRequestObject(), targetClass);
	}

	public static <T> T map(CommonResponseObject request, Class<T> targetClass) {
		return MAPPER.convertValue(request.getResponseObject(), targetClass);
	}
}
