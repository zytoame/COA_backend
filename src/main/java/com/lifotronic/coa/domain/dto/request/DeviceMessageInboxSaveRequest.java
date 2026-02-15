package com.lifotronic.coa.domain.dto.request;

import lombok.Data;

@Data
public class DeviceMessageInboxSaveRequest {
    private Long inboxId;

    private String rawJson;
}
