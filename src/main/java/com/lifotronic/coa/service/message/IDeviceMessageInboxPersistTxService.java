package com.lifotronic.coa.service.message;

import com.lifotronic.coa.domain.dto.request.DeviceMessageInboxSaveRequest;
import lombok.Data;

public interface IDeviceMessageInboxPersistTxService {

    SaveResult persist(DeviceMessageInboxSaveRequest request);

    @Data
    class SaveResult {
        private Long inboxId;
        private boolean readyToRecalculate;
        private Integer second;
        private String inspectionDate;
        private String deviceSn;
    }
}
