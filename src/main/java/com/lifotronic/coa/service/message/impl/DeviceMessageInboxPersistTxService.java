package com.lifotronic.coa.service.message.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lifotronic.coa.common.exception.BadRequestException;
import com.lifotronic.coa.domain.dto.request.DeviceMessageInboxSaveRequest;
import com.lifotronic.coa.entity.message.DeviceMessageInbox;
import com.lifotronic.coa.service.message.IDeviceMessageAuditService;
import com.lifotronic.coa.service.message.IDeviceMessageInboxService;
import com.lifotronic.coa.service.message.IDeviceMessageInboxPersistTxService;
import com.lifotronic.coa.utils.log.JsonUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class DeviceMessageInboxPersistTxService implements IDeviceMessageInboxPersistTxService {

    private final ObjectMapper objectMapper;
    private final JsonUtils jsonUtils;

    private final IDeviceMessageInboxService deviceMessageInboxService;
    private final IDeviceMessageAuditService deviceMessageAuditService;

    // 在新事务中保存 raw_json 及相关字段，记录审计差异
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public SaveResult persist(DeviceMessageInboxSaveRequest request) {
        // 必须先提交 raw_json，后续重算(新事务)才能读到最新数据
        if (request == null || request.getInboxId() == null) {
            throw new BadRequestException("inboxId不能为空");
        }
        if (request.getRawJson() == null || request.getRawJson().isBlank()) {
            throw new BadRequestException("rawJson不能为空");
        }

        DeviceMessageInbox inbox = deviceMessageInboxService.getById(request.getInboxId());
        if (inbox == null) {
            throw new BadRequestException("未找到inbox记录: " + request.getInboxId());
        }

        JsonNode newRoot;
        try {
            newRoot = objectMapper.readTree(request.getRawJson());
        } catch (Exception e) {
            throw new BadRequestException("rawJson不是合法JSON");
        }

        JsonNode oldRoot = null;
        if (inbox.getRawJson() != null && !inbox.getRawJson().isBlank()) {
            try {
                oldRoot = objectMapper.readTree(inbox.getRawJson());
            } catch (Exception ignored) {
                oldRoot = null;
            }
        }

        // 记录字段级差异
        recordAuditDiff(inbox, oldRoot, newRoot);

        // 提取关键字段：层析柱序列号，检测模式
        String columnSn = normalize(readText(newRoot, "device_data", "records", "column_sn"));
        String mode = normalize(readText(newRoot, "device_data", "mode"));

        // 规则：允许 columnSn 从 A 改成 B，但不允许被清空。
        if (isBlank(columnSn)) {
            throw new BadRequestException("column_sn不能为空");
        }

        // 提取关键字段：设备序列号
        String deviceSn = normalize(readText(newRoot, "device_data", "SN"));
        if (isBlank(deviceSn)) {
            deviceSn = normalize(readText(newRoot, "device_data", "sn"));
        }

        // 提取关键字段：检测日期，检测秒数
        String inspectionDate = normalize(readText(newRoot, "device_data", "records", "inspection_date"));
        Integer second = readInteger(newRoot, "device_data", "records", "second");

        // 记录关键字段缺失项（JSON数组字符串），用于前端提示。
        // 保存动作本身不做判定，也不根据 inspectionDate/second 推断“是否可判定”。
        String missingFields = buildMissingFieldsJson(columnSn, inspectionDate, second, deviceSn);

        DeviceMessageInbox update = new DeviceMessageInbox();
        update.setId(inbox.getId());
        update.setRawJson(request.getRawJson());
        update.setColumnSn(isBlank(columnSn) ? null : columnSn);
        update.setMode(isBlank(mode) ? null : mode);
        update.setMissingFields(missingFields);
        update.setErrorMessage(null);
        update.setStatus(isBlank(columnSn) ? DeviceMessageInbox.STATUS_FAILED : DeviceMessageInbox.STATUS_UNDETERMINED);
        deviceMessageInboxService.updateById(update);

        SaveResult result = new SaveResult();
        result.setInboxId(inbox.getId());
        result.setReadyToRecalculate(!isBlank(columnSn));
        result.setDeviceSn(deviceSn);
        result.setInspectionDate(inspectionDate);
        result.setSecond(second);
        return result;
    }

    // 记录字段差异
    private void recordAuditDiff(DeviceMessageInbox inbox, JsonNode oldRoot, JsonNode newRoot) {
        // 将 JSON 扁平化为 path->value，记录每次人工保存 raw_json 造成的字段级差异，便于追溯。
        // path 规则：按 JSON 层级用 '.' 连接，如 device_data.records.inspection_date。
        Map<String, String> oldMap = new HashMap<>();
        Map<String, String> newMap = new HashMap<>();
        flatten(oldRoot, "", oldMap);
        flatten(newRoot, "", newMap);

        Set<String> keys = new HashSet<>();
        keys.addAll(oldMap.keySet());
        keys.addAll(newMap.keySet());

        String columnSnForAudit = normalize(readText(newRoot, "device_data", "records", "column_sn"));
        if (isBlank(columnSnForAudit)) {
            columnSnForAudit = normalize(inbox.getColumnSn());
        }

        for (String k : keys) {
            String oldVal = oldMap.get(k);
            String newVal = newMap.get(k);
            if (Objects.equals(oldVal, newVal)) {
                continue;
            }
            deviceMessageAuditService.recordAudit(inbox.getId(), columnSnForAudit, k, oldVal, newVal);
        }
    }

    // 扁平化 JSON 节点为 path->value 映射
    private void flatten(JsonNode node, String prefix, Map<String, String> out) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            if (!prefix.isBlank()) {
                out.put(prefix, "");
            }
            return;
        }
        if (node.isObject()) {
            node.fields().forEachRemaining(e -> {
                String next = prefix.isBlank() ? e.getKey() : prefix + "." + e.getKey();
                flatten(e.getValue(), next, out);
            });
            return;
        }
        if (node.isArray()) {
            // 数组不展开：以整体 JSON 字符串参与比对，避免路径爆炸且更符合“字段级审计”的粒度。
            out.put(prefix, node.toString());
            return;
        }
        out.put(prefix, node.asText(""));
    }

    // 读取指定路径的文本值
    private String readText(JsonNode root, String... path) {
        if (root == null) {
            return null;
        }
        JsonNode cur = root;
        for (String p : path) {
            cur = cur.path(p);
        }
        if (cur.isMissingNode() || cur.isNull()) {
            return null;
        }
        if (cur.isTextual()) {
            return cur.asText();
        }
        if (cur.isNumber() || cur.isBoolean()) {
            return cur.asText();
        }
        return cur.toString();
    }

    // 读取指定路径的整数值
    private Integer readInteger(JsonNode root, String... path) {
        // second 在不同设备版本中可能是字符串/数字；这里统一用字符串解析后转 Integer。
        String txt = readText(root, path);
        if (isBlank(txt)) {
            return null;
        }
        try {
            return Integer.valueOf(txt.trim());
        } catch (Exception e) {
            return null;
        }
    }

    // 构建缺失字段的 JSON 数组字符串
    private String buildMissingFieldsJson(String columnSn, String inspectionDate, Integer second, String deviceSn) {
        List<String> missing = new ArrayList<>();
        if (isBlank(columnSn)) {
            missing.add("columnSn");
        }
        if (isBlank(inspectionDate)) {
            missing.add("inspectionDate");
        }
        if (second == null) {
            missing.add("second");
        }
        if (isBlank(deviceSn)) {
            missing.add("deviceSn");
        }
        return jsonUtils.toJson(missing);
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private String normalize(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isBlank() ? null : t;
    }

}
