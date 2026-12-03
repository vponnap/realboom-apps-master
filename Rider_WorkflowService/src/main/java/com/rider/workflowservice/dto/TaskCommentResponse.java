package com.rider.workflowservice.dto;

import java.util.Date;

public record TaskCommentResponse(String id, String taskId, String author, Date at, String text) {
}
