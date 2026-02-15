package com.lifotronic.coa.service.message;

import com.baomidou.mybatisplus.extension.service.IService;
import com.lifotronic.coa.entity.message.DeviceMessageAudit;

public interface IDeviceMessageAuditService extends IService<DeviceMessageAudit> {
    void recordAudit(Long inboxId, String columnSn, String fieldPath, String oldValue, String newValue);
}
