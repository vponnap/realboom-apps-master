package com.railcab.reports.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonInclude.Include;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.railcab.reports.constants.EnumHelper.OperationsEnum;
import com.railcab.reports.constants.EnumHelper.SaveAction;
import com.railcab.reports.constants.EnumHelper.SortOrderEnum;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(Include.NON_NULL)
public class CommonRequestObject {
	private String id;
	private String jobId;
	private String metadataId;
	private String updEncryptionIndex;
	private Boolean autoSave;
	@JsonPropertyDescription("Action to be performed on the system configuration. "
			+ "AUTO_SAVE saves the configuration as a draft without decrypting sensitive fields. "
			+ "FINAL_SUBMIT performs final submission and triggers decryption of sensitive fields.")
	private SaveAction action;
	private boolean success;
	private String message; // Optional message related to the request (e.g., error or info)
	private Object requestObject; // Payload of the request or response
	private Integer page; // Optional pagination info: current page number
	private Integer size; // Optional pagination info: page size
	private String sortField; // Optional sorting: field to sort by
	private SortOrderEnum sortOrder; // Optional sorting: ASC / DESC
	private OperationsEnum operation; // Enum representing the type of operation
	private String collectionName; // Optional: DB collection/table associated with the request
	private List<Object> searchAfter;
	private String sourceCollection;
	private String productName;

	/**
	 * Convenience static builder for creating a basic request/response object.
	 * Example usage: CommonRequestObject obj =
	 * CommonRequestObject.buildRequest(true, "Operation successful", data);
	 *
	 * @param success       whether the request succeeded
	 * @param message       optional message
	 * @param requestObject payload
	 * @return new CommonRequestObject instance
	 */
	public static CommonRequestObject buildRequest(boolean success, String message, Object requestObject) {
		CommonRequestObject commonRequestObject = new CommonRequestObject();
		commonRequestObject.setSuccess(success);
		commonRequestObject.setMessage(message);
		commonRequestObject.setRequestObject(requestObject);
		return commonRequestObject;
	}
}
