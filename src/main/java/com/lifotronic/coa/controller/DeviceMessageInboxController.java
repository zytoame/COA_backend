package com.lifotronic.coa.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lifotronic.coa.domain.dto.request.DeviceMessageInboxSaveRequest;
import com.lifotronic.coa.domain.dto.response.ApiResult;
import com.lifotronic.coa.entity.message.DeviceMessageInbox;
import com.lifotronic.coa.service.message.IDeviceMessageInboxColumnSnService;
import com.lifotronic.coa.service.message.IDeviceMessageInboxSaveService;
import com.lifotronic.coa.service.message.IDeviceMessageInboxService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/system/device-message-inbox")
@RequiredArgsConstructor
@Tag(name = "设备消息收件箱")
public class DeviceMessageInboxController {

    private final IDeviceMessageInboxService deviceMessageInboxService;
    private final IDeviceMessageInboxSaveService deviceMessageInboxSaveService;
    private final IDeviceMessageInboxColumnSnService deviceMessageInboxColumnSnService;

    @GetMapping("/search")
    @Operation(summary = "分页查询设备消息收件箱")
    public Page<DeviceMessageInbox> search(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String columnSn,
            @RequestParam(required = false) String mode
    ) {
        LambdaQueryWrapper<DeviceMessageInbox> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(status)) {
            wrapper.eq(DeviceMessageInbox::getStatus, status);
        }
        if (StringUtils.hasText(columnSn)) {
            wrapper.eq(DeviceMessageInbox::getColumnSn, columnSn);
        }
        if (StringUtils.hasText(mode)) {
            wrapper.eq(DeviceMessageInbox::getMode, mode);
        }
        wrapper.orderByDesc(DeviceMessageInbox::getReceivedAt);
        return deviceMessageInboxService.page(new Page<>(pageNum, pageSize), wrapper);
    }

    @PostMapping("/save")
    @Operation(summary = "保存raw_json并自动重新判定")
    public ApiResult save(@RequestBody DeviceMessageInboxSaveRequest request) {
        boolean ok = deviceMessageInboxSaveService.saveAndRecalculate(request);
        return ApiResult.ok(ok);
    }

    @PostMapping("/check-column-sn")
    @Operation(summary = "保存前预检查columnSn（用于前端二次确认弹窗）")
    public ApiResult checkColumnSn(@RequestBody java.util.Map<String, Object> request) {
        Long inboxId = request == null ? null : (request.get("inboxId") == null ? null : Long.valueOf(String.valueOf(request.get("inboxId"))));
        String columnSn = request == null ? null : (request.get("columnSn") == null ? null : String.valueOf(request.get("columnSn")));
        return ApiResult.ok(deviceMessageInboxColumnSnService.checkColumnSn(inboxId, columnSn));
    }
}
