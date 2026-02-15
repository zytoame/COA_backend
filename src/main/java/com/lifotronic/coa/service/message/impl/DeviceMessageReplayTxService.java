package com.lifotronic.coa.service.message.impl;

import com.lifotronic.coa.service.Column.impl.DeviceDataServiceImpl;
import com.lifotronic.coa.entity.message.DeviceMessageInbox;
import com.lifotronic.coa.service.message.IDeviceMessageInboxService;
import com.lifotronic.coa.service.message.IDeviceMessageReplayTxService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DeviceMessageReplayTxService implements IDeviceMessageReplayTxService {

    private final DeviceDataServiceImpl deviceDataService;
    private final IDeviceMessageInboxService deviceMessageInboxService;

    /**
     * 保存 raw_json 之后，在新事务中回放接收链路，确保能读到最新 raw_json 并覆盖更新业务表。
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    @Override
    public boolean replay(Long inboxId) {
        deviceDataService.replayInbox(inboxId);

        DeviceMessageInbox inbox = deviceMessageInboxService.getById(inboxId);
        if (inbox == null) {
            return false;
        }
        return DeviceMessageInbox.STATUS_PROCESSED.equals(inbox.getStatus());
    }
}
