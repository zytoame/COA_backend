package com.lifotronic.coa.service.message.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lifotronic.coa.entity.message.DeviceMessageAudit;
import com.lifotronic.coa.mapper.message.DeviceMessageAuditMapper;
import com.lifotronic.coa.service.message.IDeviceMessageAuditService;
import com.lifotronic.coa.utils.user.UserContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class DeviceMessageAuditServiceImpl extends ServiceImpl<DeviceMessageAuditMapper, DeviceMessageAudit> implements IDeviceMessageAuditService {

    // 人工补录/修复操作标识
    private static final String ACTION_MANUAL_PATCH = "MANUAL_PATCH";

    // 记录人工补录/修复引起的字段变更，用于追溯是谁在何时改了什么
    @Override
    public void recordAudit(Long inboxId, String columnSn, String fieldPath, String oldValue, String newValue) {
        DeviceMessageAudit audit = new DeviceMessageAudit();
        audit.setInboxId(inboxId);
        audit.setColumnSn(columnSn);
        audit.setOperatorId(UserContext.getUser());
        audit.setAction(ACTION_MANUAL_PATCH);
        audit.setFieldPath(fieldPath);
        audit.setOldValue(oldValue);
        audit.setNewValue(newValue);
        audit.setCreatedAt(LocalDateTime.now());
        baseMapper.insert(audit);
    }
}
