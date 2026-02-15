package com.lifotronic.coa.service.message;

import com.baomidou.mybatisplus.extension.service.IService;
import com.lifotronic.coa.entity.message.DeviceMessageInbox;

public interface IDeviceMessageInboxService extends IService<DeviceMessageInbox> {
    Long createInbox(DeviceMessageInbox inbox);
    boolean markProcessed(Long id, String status, String errorMessage);
}
