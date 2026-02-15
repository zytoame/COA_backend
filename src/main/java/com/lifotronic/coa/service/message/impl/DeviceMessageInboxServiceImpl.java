package com.lifotronic.coa.service.message.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lifotronic.coa.entity.message.DeviceMessageInbox;
import com.lifotronic.coa.mapper.message.DeviceMessageInboxMapper;
import com.lifotronic.coa.service.message.IDeviceMessageInboxService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class DeviceMessageInboxServiceImpl extends ServiceImpl<DeviceMessageInboxMapper, DeviceMessageInbox> implements IDeviceMessageInboxService {

    /**
     * 创建消息（补齐默认字段并入库）
     */
    @Override
    public Long createInbox(DeviceMessageInbox inbox) {
        // receivedAt/status 作为收件箱的基础状态，缺省时自动填充
        if (inbox.getReceivedAt() == null) {
            inbox.setReceivedAt(LocalDateTime.now());
        }
        if (inbox.getStatus() == null || inbox.getStatus().isBlank()) {
            inbox.setStatus(DeviceMessageInbox.STATUS_RECEIVED);
        }
        save(inbox);
        return inbox.getId();
    }

    /**
     * 标记消息处理状态，更新到数据库
     */
    @Override
    public boolean markProcessed(Long id, String status, String errorMessage) {
        if (id == null) {
            return false;
        }
        // 这里只做字段级更新，避免把其他列覆盖成 null
        DeviceMessageInbox inbox = new DeviceMessageInbox();
        inbox.setId(id);
        inbox.setStatus(status);
        inbox.setErrorMessage(errorMessage);
        inbox.setProcessedAt(LocalDateTime.now());
        return updateById(inbox);
    }
}
