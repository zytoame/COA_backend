package com.lifotronic.coa.service.message.impl;

import com.lifotronic.coa.common.exception.BadRequestException;
import com.lifotronic.coa.entity.Column.ChromatographyColumn;
import com.lifotronic.coa.entity.message.DeviceMessageInbox;
import com.lifotronic.coa.service.Column.IChromatographyColumnService;
import com.lifotronic.coa.service.message.IDeviceMessageInboxColumnSnService;
import com.lifotronic.coa.service.message.IDeviceMessageInboxService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DeviceMessageInboxColumnSnServiceImpl implements IDeviceMessageInboxColumnSnService {

    private final IDeviceMessageInboxService deviceMessageInboxService;
    private final IChromatographyColumnService chromatographyColumnService;

    @Override
    public Map<String, Object> checkColumnSn(Long inboxId, String columnSn) {
        if (inboxId == null) {
            throw new BadRequestException("inboxId不能为空");
        }
        if (columnSn == null || columnSn.trim().isEmpty()) {
            throw new BadRequestException("columnSn不能为空");
        }

        DeviceMessageInbox inbox = deviceMessageInboxService.getById(inboxId);
        if (inbox == null) {
            throw new BadRequestException("未找到inbox记录: " + inboxId);
        }

        String normalized = columnSn.trim();
        String existing = inbox.getColumnSn() == null ? null : inbox.getColumnSn().trim();
        if (existing != null && !existing.isEmpty() && !existing.equals(normalized)) {
            throw new BadRequestException("column_sn不允许修改");
        }

        ChromatographyColumn column = chromatographyColumnService.getChromatographyColumn(normalized);
        boolean exists = column != null;

        Map<String, Object> result = new HashMap<>();
        result.put("inboxId", inboxId);
        result.put("columnSn", normalized);
        result.put("action", exists ? "EXISTS" : "NEW");
        result.put("needConfirm", true);
        result.put("title", exists ? "将更新已有层析柱信息" : "将新增层析柱信息");
        result.put(
                "description",
                exists
                        ? "系统已存在该层析柱序列号的记录。继续提交将更新该层析柱相关信息并重新判定。"
                        : "系统未找到该层析柱序列号的记录。继续提交将创建新的层析柱记录并重新判定。"
        );
        return result;
    }
}
