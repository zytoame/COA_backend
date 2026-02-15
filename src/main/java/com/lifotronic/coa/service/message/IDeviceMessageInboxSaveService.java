package com.lifotronic.coa.service.message;

import com.lifotronic.coa.domain.dto.request.DeviceMessageInboxSaveRequest;

public interface IDeviceMessageInboxSaveService {
    boolean saveAndRecalculate(DeviceMessageInboxSaveRequest request);
}
