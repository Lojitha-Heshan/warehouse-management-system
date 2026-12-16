package com.scwms.analytics.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CaptureSnapshotRequest(
        @NotBlank(message = "Snapshot label is required")
        @Size(max = 100, message = "Snapshot label must not exceed 100 characters")
        String snapshotLabel
) {
}