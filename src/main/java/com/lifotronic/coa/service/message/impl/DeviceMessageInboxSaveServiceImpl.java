package com.lifotronic.coa.service.message.impl;

import com.lifotronic.coa.domain.dto.request.DeviceMessageInboxSaveRequest;
import com.lifotronic.coa.entity.message.DeviceMessageInbox;
import com.lifotronic.coa.service.message.IDeviceMessageInboxSaveService;
import com.lifotronic.coa.service.message.IDeviceMessageInboxService;
import com.lifotronic.coa.service.message.IDeviceMessageInboxPersistTxService;
import com.lifotronic.coa.service.message.IDeviceMessageReplayTxService;
import com.lifotronic.coa.utils.log.JsonUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DeviceMessageInboxSaveServiceImpl implements IDeviceMessageInboxSaveService {

    private final IDeviceMessageInboxService deviceMessageInboxService;
    private final IDeviceMessageInboxPersistTxService deviceMessageInboxPersistTxService;
    private final IDeviceMessageReplayTxService deviceMessageReplayTxService;
    private final JsonUtils jsonUtils;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean saveAndRecalculate(DeviceMessageInboxSaveRequest request) {
        // 说明：重算在新事务中执行。
        // 如果保存也在外层事务里不提交，则重算事务读不到最新 raw_json。
        // 因此这里拆成两段：
        // 1) REQUIRES_NEW 提交保存/审计
        // 2) REQUIRES_NEW 回放接收链路，覆盖更新业务表/CV

        IDeviceMessageInboxPersistTxService.SaveResult saved = deviceMessageInboxPersistTxService.persist(request);

        try {
            return deviceMessageReplayTxService.replay(saved.getInboxId());
        } catch (Exception e) {
            DeviceMessageInbox failUpdate = new DeviceMessageInbox();
            failUpdate.setId(saved.getInboxId());
            failUpdate.setStatus(DeviceMessageInbox.STATUS_FAILED);
            failUpdate.setErrorMessage(jsonUtils.truncateErrorMessage(e.getMessage()));
            deviceMessageInboxService.updateById(failUpdate);
            return false;
        }
    }
}
