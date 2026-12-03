package com.railcab.reports.generation.delivery.dto;

import com.railcab.reports.constants.EnumHelper.DeliveryStatus;
import com.railcab.reports.constants.EnumHelper.RetryStatus;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class DeliveryResult {
	private long fileSize;
	private DeliveryStatus deliveryStatus;
	private String filePath;
	private boolean retryable;
	private RetryStatus retryStatus;
	private String failureReason;
	private boolean fileStored;
	private boolean messageSent;
}
