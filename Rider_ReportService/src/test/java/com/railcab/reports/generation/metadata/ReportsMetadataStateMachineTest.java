package com.railcab.reports.generation.metadata;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.railcab.reports.constants.EnumHelper.FileStatusEnum;
import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;

class ReportsMetadataStateMachineTest {

	@Test
	void markFailedShouldNotLeaveFileStatusInProgress() {
		ReportsMetadata metadata = new ReportsMetadata();
		metadata.setFileStatus(FileStatusEnum.IN_PROGRESS);
		metadata.setProcessingStatus(ProcessingStatus.IN_PROGRESS);

		ReportsMetadataStateMachine.markFailed(metadata, metadata.getFileStatus(), "load failed", null);

		assertEquals(ProcessingStatus.FAILED, metadata.getProcessingStatus());
		assertEquals(FileStatusEnum.FAILED, metadata.getFileStatus());
		assertEquals("load failed", metadata.getFailureReason());
	}
}
