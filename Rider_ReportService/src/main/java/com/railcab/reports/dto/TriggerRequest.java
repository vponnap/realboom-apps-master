package com.railcab.reports.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;

import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
public class TriggerRequest {

	private String productName;
	private RequestPayload requestObject;

	// acquiring-format top-level fields
	private String messageID;
	private String requestType;
	private SearchQuery searchQuery;
	private Integer pageNo;
	private Integer pageSize;
	@JsonAlias("downloadType")
	private String fileType;

	@Data
	@NoArgsConstructor
	@JsonInclude(JsonInclude.Include.NON_NULL)
	@JsonIgnoreProperties(ignoreUnknown = true)
	public static class RequestPayload {
		private String reportCode;
		@JsonAlias("merchantid")
		private String mid;
		private List<FilterEntry> filters;
		// acquiring may send productName inside requestObject
		private String productName;
	}

	@Data
	@NoArgsConstructor
	@JsonInclude(JsonInclude.Include.NON_NULL)
	@JsonIgnoreProperties(ignoreUnknown = true)
	public static class FilterEntry {
		private String fieldName;
		private String operator;
		private String fieldValue;
		private String fieldType;
	}

	@Data
	@NoArgsConstructor
	@JsonIgnoreProperties(ignoreUnknown = true)
	public static class SearchQuery {
		private Group group;
	}

	@Data
	@NoArgsConstructor
	@JsonIgnoreProperties(ignoreUnknown = true)
	public static class Group {
		private Integer criteria1;
		private List<Group> group;
		// leaf-level filter fields
		private String field;
		private String operator;
		private String value;
	}
}
