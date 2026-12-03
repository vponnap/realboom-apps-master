package com.railcab.reports.util;

import com.fasterxml.jackson.databind.ObjectMapper;

public class ObjectCloner {
	private static final ObjectMapper objectMapper = new ObjectMapper();

	public static <T> T deepCopy(T object, Class<T> clazz) {
		return objectMapper.convertValue(object, clazz);
	}

}
