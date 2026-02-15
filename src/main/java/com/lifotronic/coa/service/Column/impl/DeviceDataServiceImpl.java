package com.lifotronic.coa.service.Column.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lifotronic.coa.common.exception.BadRequestException;
import com.lifotronic.coa.common.exception.BusinessException;
import com.lifotronic.coa.common.exception.CommonException;
import com.lifotronic.coa.domain.dto.GlycationDataDTO;
import com.lifotronic.coa.domain.dto.ThalassemiaDataDTO;
import com.lifotronic.coa.domain.dto.response.validation.ColumnValidationResult;
import com.lifotronic.coa.entity.Column.ChromatographyColumn;
import com.lifotronic.coa.entity.Column.Device;
import com.lifotronic.coa.entity.business.Glycation.GlycationInspection;
import com.lifotronic.coa.entity.Column.ReagentInfo;
import com.lifotronic.coa.entity.Column.SnMapping;
import com.lifotronic.coa.entity.business.Thalassemia.ThalassemiaInspection;
import com.lifotronic.coa.mapper.Column.ChromatographyColumnMapper;
import com.lifotronic.coa.mapper.Column.DeviceMapper;
import com.lifotronic.coa.mapper.Glycation.GlycationInspectionMapper;
import com.lifotronic.coa.mapper.Column.ReagentInfoMapper;
import com.lifotronic.coa.mapper.Column.SnMappingMapper;

import com.lifotronic.coa.mapper.Thalassemia.ThaInspectionMapper;
import com.lifotronic.coa.service.Column.IChromatographyColumnService;
import com.lifotronic.coa.service.Column.IColumnValidationService;
import com.lifotronic.coa.service.Column.IDeviceDataService;
import com.lifotronic.coa.entity.message.DeviceMessageInbox;
import com.lifotronic.coa.service.message.IDeviceMessageInboxService;
import com.lifotronic.coa.service.Glycation.IGlycationDataService;
import com.lifotronic.coa.service.Glycation.IGlycationInspectionService;
import com.lifotronic.coa.service.Thalassemia.IThaDataService;
import com.lifotronic.coa.service.Thalassemia.IThaInspectionService;
import com.lifotronic.coa.utils.log.JsonUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

@Slf4j
@Service
@RequiredArgsConstructor
public class DeviceDataServiceImpl implements IDeviceDataService {
    private final ObjectMapper objectMapper = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private final IGlycationDataService glycationDataService;

    private final IColumnValidationService columnValidationService;

    private final IChromatographyColumnService chromatographyColumnService;

    private final IGlycationInspectionService glycationInspectionService;

    private final IThaInspectionService thaInspectionService;

    private final IThaDataService thaDataService;

    private final ChromatographyColumnMapper chromatographyColumnMapper;

    private final DeviceMapper deviceMapper;

    private final GlycationInspectionMapper glycationInspectionMapper;

    private final ThaInspectionMapper thaInspectionMapper;

    private final ReagentInfoMapper reagentInfoMapper;

    private final SnMappingMapper snMappingMapper;

    private final IDeviceMessageInboxService deviceMessageInboxService;

    private final JsonUtils jsonUtils;

    /**
     * 处理设备数据
     */
    @Override
    public void processDeviceData(String dataJson, String topicName) {
        Long inboxId = null;
        long startNs = System.nanoTime();
        int payloadLen = dataJson == null ? 0 : dataJson.length();
        ReentrantLock lock = null;
        try {
            // 0. 先落库原始消息（即使不合法也要存档，便于追踪与补录）
            try {
                DeviceMessageInbox inbox = buildInboxFromRawJson(dataJson, topicName);
                inboxId = deviceMessageInboxService.createInbox(inbox);
            } catch (Exception e) {
                log.warn("inbox原始消息落库失败，继续处理业务逻辑。topic={}, err={}", topicName, e.getMessage());
            }

            log.info("接收设备数据: topic={}, inboxId={}, payloadLen={}", topicName, inboxId, payloadLen);

            // 1. 同一根柱子串行处理，避免并发覆盖/乱序写
            String lockKey = extractColumnSnForLock(dataJson, inboxId);
            lock = lockForColumnSn(lockKey);

            try {
                // 2. 数据验证
                ValidationOutcome outcome = validateDeviceDataForInbox(dataJson, topicName, inboxId);
                if (outcome != ValidationOutcome.OK) {
                    long costMs = (System.nanoTime() - startNs) / 1_000_000;
                    log.warn("设备数据验证失败: topic={}, inboxId={}, payloadLen={}, costMs={}", topicName, inboxId, payloadLen, costMs);
                    return;
                }

                // 3. 根据主题解析数据并处理
                if (topicName.contains("glycation")) {
                    // 处理糖化数据
                    processGlycationData(dataJson, topicName, inboxId);
                } else if (topicName.contains("thalassemia")) {
                    // 处理地贫数据
                    processThalassemiaData(dataJson, topicName, inboxId);
                } else {
                    log.warn("未知主题类型：{}", topicName);
                }
            } finally {
                if (lock != null) {
                    lock.unlock();
                }
            }

            if (log.isDebugEnabled()) {
                long costMs = (System.nanoTime() - startNs) / 1_000_000;
                log.debug("设备数据处理完成: topic={}, inboxId={}, costMs={}", topicName, inboxId, costMs);
            }

        } catch (Exception e) {
            long costMs = (System.nanoTime() - startNs) / 1_000_000;
            log.error("处理设备数据失败: topic={}, inboxId={}, payloadLen={}, costMs={}", topicName, inboxId, payloadLen, costMs, e);
            if (inboxId != null) {
                deviceMessageInboxService.markProcessed(inboxId, DeviceMessageInbox.STATUS_FAILED, e.getMessage());
            }
            if (e instanceof CommonException) {
                throw (CommonException) e;
            }
            throw new BusinessException("数据处理失败", e);
        }
    }

    /**
     * 回放指定 inbox 的 raw_json，复用接收链路更新业务表（不会新增 inbox 记录）。
     */
    public void replayInbox(Long inboxId) {
        if (inboxId == null) {
            throw new BadRequestException("inboxId不能为空");
        }

        DeviceMessageInbox inbox = deviceMessageInboxService.getById(inboxId);
        if (inbox == null) {
            throw new BadRequestException("未找到inbox记录: " + inboxId);
        }

        String rawJson = inbox.getRawJson();
        if (rawJson == null || rawJson.isBlank()) {
            deviceMessageInboxService.markProcessed(inboxId, DeviceMessageInbox.STATUS_FAILED, "raw_json为空");
            return;
        }

        // topic 优先使用原始 topic；缺失时使用 mode 兜底（glycation/thalassemia）
        String topicName = inbox.getTopic();
        if (topicName == null || topicName.isBlank()) {
            topicName = inbox.getMode();
        }
        if (topicName == null || topicName.isBlank()) {
            topicName = "glycation";
        }

        log.info("回放inbox消息: inboxId={}, topic={}, columnSn={}", inboxId, topicName, inbox.getColumnSn());
        ReentrantLock lock = null;
        try {
            String lockKey = inbox.getColumnSn();
            if (lockKey == null || lockKey.isBlank()) {
                lockKey = extractColumnSnForLock(rawJson, inboxId);
            }
            lock = lockForColumnSn(lockKey);

            ValidationOutcome outcome = validateDeviceDataForInbox(rawJson, topicName, inboxId);
            if (outcome != ValidationOutcome.OK) {
                return;
            }

            if (topicName.contains("glycation")) {
                processGlycationData(rawJson, topicName, inboxId);
            } else if (topicName.contains("thalassemia")) {
                processThalassemiaData(rawJson, topicName, inboxId);
            } else {
                deviceMessageInboxService.markProcessed(inboxId, DeviceMessageInbox.STATUS_FAILED, "未知topic: " + topicName);
            }
        } finally {
            if (lock != null) {
                lock.unlock();
            }
        }
    }

    /**
     * 处理地贫数据
     */
    private void processThalassemiaData(String dataJson, String topicName, Long inboxId) {
        try {
            // 解析数据
            ThalassemiaDataDTO data = objectMapper.readValue(dataJson, ThalassemiaDataDTO.class);

            // 验证协议版本
            if (!"1.0".equals(data.getVersion())) {
                log.warn("不支持的协议版本: {}", data.getVersion());
                throw new BadRequestException("不支持的协议版本: " + data.getVersion());
            }

            // 提取通用信息
            String deviceSn = data.getDeviceData().getSn();
            String deviceModel = data.getDeviceData().getModel();
            String columnSn = data.getDeviceData().getRecords().getColumnSn();
            String preColumnSn = data.getDeviceData().getRecords().getPreColumnSn();
            Integer second = data.getDeviceData().getRecords().getSecond();
            String inspectionDateRaw = data.getDeviceData().getRecords().getInspectionDate();
            LocalDate inspectionDate = null;
            if (inspectionDateRaw != null && !inspectionDateRaw.isBlank()) {
                try {
                    inspectionDate = LocalDate.parse(inspectionDateRaw);
                } catch (Exception e) {
                    log.warn("地贫数据inspection_date格式不合法，按null处理。columnSn={}, inspectionDate={}", columnSn, inspectionDateRaw);
                }
            }

            if (columnSn == null || columnSn.isBlank()) {
                throw new BadRequestException("地贫数据缺少层析柱序列号");
            }

            if (deviceSn != null && !deviceSn.isBlank()) {
                saveDeviceData(deviceSn, deviceModel);
            }

            // 保存层析柱信息
            saveChromatographyColumn(columnSn, preColumnSn, deviceSn, "地贫", inspectionDate, second);

            // 保存试剂信息
            if (data.getDeviceData().getRRecords() != null) {
                var r = data.getDeviceData().getRRecords();
                insertIfNotNull(columnSn, "r_a", r.getRALot());
                insertIfNotNull(columnSn, "r_b", r.getRBLot());
                insertIfNotNull(columnSn, "r_c", r.getRCLot());
                insertIfNotNull(columnSn, "r_d", r.getRDLot());
                insertIfNotNull(columnSn, "r_l", r.getRLLot());
            }

            ColumnValidationResult validationResult = null;
            Boolean qualified = null;

            try {
                if (second != null) {
                    try {
                        thaDataService.saveThalassemiaData(data);
                    } catch (Exception e) {
                        log.warn("地贫明细数据保存失败，忽略并继续，仅保留层析柱主表记录。columnSn={}, err={}", columnSn, e.getMessage());
                    }
                }

                validationResult = columnValidationService.validateThalassemiaColumn(data);
                updateColumn(columnSn, validationResult, "thalassemia");
                qualified = validationResult.isQualified();
                if (inboxId != null) {
                    deviceMessageInboxService.markProcessed(inboxId, DeviceMessageInbox.STATUS_PROCESSED, null);
                }
            } catch (Exception e) {
                log.warn("地贫数据无法完成判定，按未判定处理。columnSn={}, err={}", columnSn, e.getMessage());
                if (inboxId != null) {
                    deviceMessageInboxService.markProcessed(inboxId, DeviceMessageInbox.STATUS_UNDETERMINED, e.getMessage());
                }
            }

            if (log.isDebugEnabled()) {
                log.debug("地贫数据处理完成: inboxId={}, columnSn={}, qualified={}", inboxId, data.getDeviceData().getRecords().getColumnSn(), qualified);
            }
        } catch (Exception e) {
            log.error("处理地贫数据失败", e);
            if (inboxId != null) {
                deviceMessageInboxService.markProcessed(inboxId, DeviceMessageInbox.STATUS_FAILED, e.getMessage());
            }
            if (e instanceof CommonException) {
                throw (CommonException) e;
            }
            throw new BusinessException("地贫数据处理失败", e);
        }
    }

    /**
     * 处理糖化数据
     */
    private void processGlycationData(String dataJson, String topicName, Long inboxId) {
        try {
            // 解析数据
            GlycationDataDTO data = objectMapper.readValue(dataJson, GlycationDataDTO.class);

            // 验证协议版本
            if (!"1.0".equals(data.getVersion())) {
                log.warn("不支持的协议版本: {}", data.getVersion());
                throw new BadRequestException("不支持的协议版本: " + data.getVersion());
            }

            // 提取通用信息
            String deviceSn = data.getDeviceData().getSn();
            String deviceModel = data.getDeviceData().getModel();
            String columnSn = data.getDeviceData().getRecords().getColumnSn();
            String preColumnSn = data.getDeviceData().getRecords().getPreColumnSn();
            Integer second = data.getDeviceData().getRecords().getSecond();
            if (log.isDebugEnabled()) {
                log.debug("糖化数据解析完成: inboxId={}, columnSn={}, preColumnSn={}, deviceSn={}, model={}, second={}",
                        inboxId, columnSn, preColumnSn, deviceSn, deviceModel, second);
            }

            LocalDate inspectionDate = null;
            try {
                inspectionDate = data.getDeviceData().getRecords().getInspectionDate();
            } catch (Exception e) {
                log.warn("糖化数据inspection_date格式不合法，按null处理。columnSn={}", columnSn);
            }

            if (columnSn == null || columnSn.isBlank()) {
                throw new BadRequestException("糖化数据缺少层析柱序列号");
            }

            if (deviceSn != null) {
                saveDeviceData(deviceSn, deviceModel);
            }

            // 保存试剂信息
            if (data.getDeviceData().getRRecords() != null) {
                var r = data.getDeviceData().getRRecords();
                insertIfNotNull(columnSn, "r_a", r.getRALot());
                insertIfNotNull(columnSn, "r_b", r.getRBLot());
                insertIfNotNull(columnSn, "r_c", r.getRCLot());
                insertIfNotNull(columnSn, "r_d", r.getRDLot());
                insertIfNotNull(columnSn, "r_l", r.getRLLot());
            }

            // 保存层析柱信息
            saveChromatographyColumn(columnSn, preColumnSn, deviceSn, "糖化", inspectionDate, second);

            ColumnValidationResult validationResult = null;
            Boolean qualified = null;

            try {
                if (second != null) {
                    try {
                        glycationDataService.saveGlycationData(data);
                    } catch (Exception e) {
                        log.warn("糖化明细数据保存失败，忽略并继续，仅保留层析柱主表记录。columnSn={}, err={}", columnSn, e.getMessage());
                    }
                }

                validationResult = columnValidationService.validateGlycationColumn(data);
                updateColumn(columnSn, validationResult, "glycation");
                qualified = validationResult.isQualified();
                if (inboxId != null) {
                    deviceMessageInboxService.markProcessed(inboxId, DeviceMessageInbox.STATUS_PROCESSED, null);
                }
            } catch (Exception e) {
                log.warn("糖化数据无法完成判定，按未判定处理。columnSn={}, err={}", columnSn, e.getMessage());
                if (inboxId != null) {
                    deviceMessageInboxService.markProcessed(inboxId, DeviceMessageInbox.STATUS_UNDETERMINED, e.getMessage());
                }
            }

            log.info("糖化数据处理完成，层析柱SN: {}, 合格状态: {}",
                    data.getDeviceData().getRecords().getColumnSn(),
                    qualified);
        } catch (Exception e) {
            log.error("处理糖化数据失败", e);
            if (inboxId != null) {
                deviceMessageInboxService.markProcessed(inboxId, DeviceMessageInbox.STATUS_FAILED, e.getMessage());
            }
            if (e instanceof CommonException) {
                throw (CommonException) e;
            }
            throw new BusinessException("糖化数据处理失败", e);
        }
    }

    /**
     * 保存设备信息
     */
    @Override
    public void saveDeviceData(String sn, String model) {
        Device device = new Device();
        device.setSn(sn);
        device.setModel(model);

        Device existingDevice = deviceMapper.selectOne(
                new QueryWrapper<Device>()
                        .eq("SN", sn)
        );

        if (existingDevice != null) {
            device.setId(existingDevice.getId());
            deviceMapper.updateById(device);
        } else {
            deviceMapper.insert(device);
        }
    }

    // 试剂信息
    private void insertIfNotNull(String columnSn, String type, String batchNo) {
        if (batchNo == null || batchNo.trim().isEmpty()) {
            return;
        }

        try {
            String normalized = batchNo.trim();
            ReagentInfo existing = reagentInfoMapper.selectOne(
                    new QueryWrapper<ReagentInfo>()
                            .eq("column_sn", columnSn)
                            .eq("reagent_type", type)
                            .orderByDesc("created_at")
                            .last("limit 1")
            );

            ReagentInfo reagent = new ReagentInfo();
            reagent.setColumnSn(columnSn);
            reagent.setReagentType(type);
            reagent.setReagentBatchNo(normalized);

            if (existing != null) {
                reagent.setId(existing.getId());
                reagentInfoMapper.updateById(reagent);
            } else {
                reagentInfoMapper.insert(reagent);
            }
        } catch (Exception e) {
            // 试剂信息不是判定主流程，失败时不影响整体处理
            log.debug("试剂信息落库失败，忽略继续. columnSn={}, type={}, err={}", columnSn, type, e.getMessage());
        }
    }

    /**
     * 更新层析柱状态
     */
    private void updateColumn(String columnSn, ColumnValidationResult result, String type) {
        String status = result.isQualified() ? "合格" : "不合格";

        //更新层析柱表中的状态
        ChromatographyColumn column = chromatographyColumnService.getChromatographyColumn(columnSn);
        if (column != null) {
            column.setStatus(status);
            column.setCvValue(result.getCvValue());
            column.setPeakTime(result.getPeakTime());
            column.setSetTemperature(result.getSetTemperature());
            column.setPressure(result.getPressure());
            column.setSuggestion(result.getSuggestion());
            chromatographyColumnMapper.updateById(column);
        } else {
            log.warn("未找到状态对应的层析柱记录: sn={}", columnSn);
        }

        // 更新cv值
        if ("glycation".equals(type)) {
            GlycationInspection info = glycationInspectionService.getInspectionData(columnSn);
            if (info != null) {
                info.setCvValue(result.getCvValue());
                glycationInspectionMapper.updateById(info);
            } else {
                log.warn("未找到cv值对应的层析柱记录: sn={}", columnSn);
            }
        } else if ("thalassemia".equals(type)) {
            ThalassemiaInspection info = thaInspectionService.getInspectionData(columnSn);
            if (info != null) {
                info.setA1cCvValue(result.getA1cCValue());
                info.setA2CvValue(result.getA2CValue());
                info.setFCvValue(result.getFCvValue());
                thaInspectionMapper.updateById(info);
            } else {
                log.warn("未找到地貧cv值对应的层析柱记录: sn={}", columnSn);
            }
        }

    }

    // 保存层析柱信息，回填成品序列号和工单号
    private void saveChromatographyColumn(String columnSn, String preColumnSn, String deviceSn, String dataType, LocalDate inspectionDate, Integer second) {
        // 调用ChromatographyColumnMapper保存层析柱信息
        ChromatographyColumn column = new ChromatographyColumn();
        column.setColumnSn(columnSn);
        column.setPreprocessColumnSn(preColumnSn);
        column.setDeviceSn(deviceSn);
        column.setSeconds(second);
        // 缺inspectionDate/second时直接标记为“未判定”，便于前端列表与人工补录
        if (inspectionDate == null) {
            column.setStatus("未判定");
        } else {
            column.setStatus("测试中");
        }
        column.setMode(dataType);
        column.setInspectionDate(inspectionDate);

        ChromatographyColumn existing = chromatographyColumnService.getChromatographyColumn(columnSn);
        if (existing != null) {
            column.setId(existing.getId());
            chromatographyColumnMapper.updateById(column);
            log.info("更新层析柱信息: sn={}", column.getColumnSn());
        } else {
            chromatographyColumnMapper.insert(column);
            log.info("新增层析柱信息: sn={}", column.getColumnSn());
        }

        // 设备首次检测上报创建柱子记录后，按 columnSn 从 sn_mapping 回填（仅回填为空字段，不覆盖已有值）
        try {
            // 获取上面保存的柱子记录
            ChromatographyColumn saved = chromatographyColumnService.getChromatographyColumn(columnSn);
            if (saved == null) {
                return;
            }

            // 判断是否已有成品序列号和工单号
            boolean productSnMissing = !StringUtils.hasText(saved.getProductSn());
            boolean aufnrMissing = !StringUtils.hasText(saved.getAufnr());
            if (!productSnMissing && !aufnrMissing) {
                return;
            }

            // 根据自编序列号查询对应的工单号和成品序列号
            SnMapping mapping = snMappingMapper.selectOne(new LambdaQueryWrapper<SnMapping>()
                    .eq(SnMapping::getColumnSn, columnSn)
                    .last("limit 1"));
            if (mapping == null) {
                return;
            }

            ChromatographyColumn patch = new ChromatographyColumn();
            patch.setId(saved.getId());

            // 判断是否需要更新
            boolean needUpdate = false;
            if (productSnMissing && StringUtils.hasText(mapping.getProductSn())) {
                patch.setProductSn(mapping.getProductSn().trim());
                needUpdate = true;
            }
            if (aufnrMissing && StringUtils.hasText(mapping.getAufnr())) {
                patch.setAufnr(mapping.getAufnr().trim());
                needUpdate = true;
            }
            if (needUpdate) {
                chromatographyColumnMapper.updateById(patch);
            }
        } catch (Exception e) {
            // 回填不是判定主流程，失败时不影响设备数据接收
            log.warn("sn_mapping回填工单/成品序列号失败，忽略继续。columnSn={}, err={}", columnSn, e.getMessage());
        }
    }

    /**
     * 构建消息收件箱
     */
    private DeviceMessageInbox buildInboxFromRawJson(String dataJson, String topicName) {
        DeviceMessageInbox inbox = new DeviceMessageInbox();

        // 1) 解析最小字段（不依赖DTO，避免字段变动导致解析失败）
        String columnSn = null;
        String mode = null;
        String inspectionDate = null;
        JsonNode secondNode = null;
        String deviceSn = null;

        try {
            JsonNode root = objectMapper.readTree(dataJson);
            JsonNode deviceData = root.path("device_data");
            mode = deviceData.path("mode").asText(null);
            deviceSn = deviceData.path("SN").asText(null);
            if (deviceSn == null || deviceSn.isBlank()) {
                deviceSn = deviceData.path("sn").asText(null);
            }

            JsonNode records = deviceData.path("records");
            columnSn = records.path("column_sn").asText(null);
            inspectionDate = records.path("inspection_date").asText(null);
            secondNode = records.path("second");
        } catch (Exception e) {
            // 解析失败也要存raw，missing_fields留空即可
        }

        // 2) 推断mode（避免mode缺失时无法检索）
        if (mode == null || mode.isBlank()) {
            if (topicName != null && topicName.contains("thalassemia")) {
                mode = "thalassemia";
            } else if (topicName != null && topicName.contains("glycation")) {
                mode = "glycation";
            }
        }

        // 3) 计算缺失字段列表（JSON字符串）
        List<String> missing = new ArrayList<>();
        if (columnSn == null || columnSn.isBlank()) {
            missing.add("columnSn");
        }
        if (inspectionDate == null || inspectionDate.isBlank()) {
            missing.add("inspectionDate");
        }
        if (secondNode == null || secondNode.isMissingNode() || secondNode.isNull()) {
            missing.add("second");
        }
        if (deviceSn == null || deviceSn.isBlank()) {
            missing.add("deviceSn");
        }

        String missingFieldsJson = jsonUtils.toJson(missing);

        inbox.setColumnSn(columnSn);
        inbox.setMode(mode);
        inbox.setTopic(topicName);
        inbox.setRawJson(dataJson);
        inbox.setMissingFields(missingFieldsJson);
        inbox.setStatus(DeviceMessageInbox.STATUS_RECEIVED);
        return inbox;
    }

    // 验证设备数据
    @Override
    public boolean validateDeviceData(String dataJson, String topicName) {
        try {
            if (dataJson == null || dataJson.trim().isEmpty()) {
                log.error("设备数据或设备数据主体为空");
                return false;
            }

            // 最小校验：避免DTO字段变动造成 validate 与后续处理不一致
            JsonNode root;
            try {
                root = objectMapper.readTree(dataJson);
            } catch (Exception e) {
                log.error("设备数据JSON解析失败: {}", e.getMessage());
                return false;
            }

            String version = root.path("Version").asText(null);
            if (version == null || version.isBlank()) {
                log.error("设备数据缺少version字段");
                return false;
            }
            if (!"1.0".equals(version)) {
                log.error("不支持的协议版本: {}", version);
                return false;
            }

            JsonNode deviceData = root.path("device_data");
            if (deviceData.isMissingNode() || deviceData.isNull()) {
                log.error("设备数据缺少device_data字段");
                return false;
            }
            JsonNode records = deviceData.path("records");
            if (records.isMissingNode() || records.isNull()) {
                log.error("设备数据缺少records字段");
                return false;
            }

            String columnSn = records.path("column_sn").asText(null);
            if (columnSn == null || columnSn.trim().isEmpty()) {
                log.error("设备数据缺少层析柱序列号");
                return false;
            }

            return true;
        } catch (Exception e) {
            log.error("数据验证失败", e);
            return false;
        }
    }

    // 验证结果枚举
    private enum ValidationOutcome {
        OK,
        FAILED,
        UNDETERMINED
    }

    // 验证设备数据并更新收件箱状态
    private ValidationOutcome validateDeviceDataForInbox(String dataJson, String topicName, Long inboxId) {
        try {
            if (!validateDeviceData(dataJson, topicName)) {
                if (inboxId != null) {
                    deviceMessageInboxService.markProcessed(inboxId, DeviceMessageInbox.STATUS_FAILED, "设备数据验证失败");
                }
                return ValidationOutcome.FAILED;
            }

            JsonNode root;
            try {
                root = objectMapper.readTree(dataJson);
            } catch (Exception e) {
                if (inboxId != null) {
                    deviceMessageInboxService.markProcessed(inboxId, DeviceMessageInbox.STATUS_FAILED, "设备数据JSON解析失败");
                }
                return ValidationOutcome.FAILED;
            }

            JsonNode deviceData = root.path("device_data");
            JsonNode records = deviceData.path("records");

            // 检查pressure字段，为空则标记为未判定
            JsonNode pressureNode = records.get("pressure");
            if (pressureNode == null || pressureNode.isNull() || (pressureNode.isTextual() && pressureNode.asText().isBlank())) {
                if (inboxId != null) {
                    deviceMessageInboxService.markProcessed(inboxId, DeviceMessageInbox.STATUS_UNDETERMINED, "pressure缺失");
                }
                return ValidationOutcome.UNDETERMINED;
            }

            // 检查set_temperature字段，为空则标记为未判定
            JsonNode setTemperatureNode = records.get("set_temperature");
            if (setTemperatureNode == null || setTemperatureNode.isNull() || (setTemperatureNode.isTextual() && setTemperatureNode.asText().isBlank())) {
                if (inboxId != null) {
                    deviceMessageInboxService.markProcessed(inboxId, DeviceMessageInbox.STATUS_UNDETERMINED, "set_temperature缺失");
                }
                return ValidationOutcome.UNDETERMINED;
            }

            // 检查peak_time字段，为空则标记为未判定
            String peakTimeKey = (topicName != null && topicName.contains("thalassemia")) ? "a1c_peak_time" : "peak_time";
            JsonNode peakTimeNode = records.get(peakTimeKey);
            if (peakTimeNode == null || peakTimeNode.isNull() || (peakTimeNode.isTextual() && peakTimeNode.asText().isBlank())) {
                if (inboxId != null) {
                    deviceMessageInboxService.markProcessed(inboxId, DeviceMessageInbox.STATUS_UNDETERMINED, peakTimeKey + "缺失");
                }
                return ValidationOutcome.UNDETERMINED;
            }

            // 检查EV_records字段，为空则标记为未判定
            JsonNode evNode = deviceData.get("EV_records");
            if (isEmptyEvRecords(evNode)) {
                if (inboxId != null) {
                    deviceMessageInboxService.markProcessed(inboxId, DeviceMessageInbox.STATUS_UNDETERMINED, "EV_records缺失");
                }
                return ValidationOutcome.UNDETERMINED;
            }

            return ValidationOutcome.OK;
        } catch (Exception e) {
            if (inboxId != null) {
                deviceMessageInboxService.markProcessed(inboxId, DeviceMessageInbox.STATUS_FAILED, e.getMessage());
            }
            return ValidationOutcome.FAILED;
        }
    }

    // 检查EV_records是否为空
    private boolean isEmptyEvRecords(JsonNode evNode) {
        if (evNode == null || evNode.isNull() || evNode.isMissingNode()) {
            return true;
        }
        if (evNode.isTextual()) {
            String evText = evNode.asText();
            if (evText == null) {
                return true;
            }
            String normalized = evText.trim();
            return normalized.isBlank() || "[]".equals(normalized);
        }
        if (evNode.isArray()) {
            return evNode.size() == 0;
        }
        if (evNode.isObject()) {
            JsonNode f = evNode.get("f_EV");
            JsonNode a1c = evNode.get("a1c_EV");
            JsonNode a2 = evNode.get("a2_EV");
            boolean fEmpty = (f == null || f.isNull() || (f.isTextual() && f.asText().isBlank()));
            boolean a1cEmpty = (a1c == null || a1c.isNull() || (a1c.isTextual() && a1c.asText().isBlank()));
            boolean a2Empty = (a2 == null || a2.isNull() || (a2.isTextual() && a2.asText().isBlank()));
            return fEmpty && a1cEmpty && a2Empty;
        }
        return false;
    }

    // 分段锁初始化，锁槽数量
    private static final int COLUMN_LOCK_STRIPES = 1024;
    // 锁数组
    private static final ReentrantLock[] COLUMN_LOCKS = new ReentrantLock[COLUMN_LOCK_STRIPES];

    static {
        for (int i = 0; i < COLUMN_LOCKS.length; i++) {
            COLUMN_LOCKS[i] = new ReentrantLock();
        }
    }

    // 分段锁，根据层析柱序列号获取锁并立即加锁，调用需要在finally块中解锁
    private ReentrantLock lockForColumnSn(String columnSn) {
        // 处理空层析柱情况
        String key = (columnSn == null || columnSn.isBlank()) ? "__UNKNOWN_COLUMN__" : columnSn.trim();
        // 计算哈希索引（确保非负）
        int idx = (key.hashCode() & 0x7fffffff) % COLUMN_LOCK_STRIPES;
        // 获取对应的锁并立即加锁
        ReentrantLock lock = COLUMN_LOCKS[idx];
        // 已经获取锁
        lock.lock();
        // 返回锁对象，便于后续解锁
        return lock;
    }

    // 从设备数据中提取层析柱序列号，用于加锁
    private String extractColumnSnForLock(String dataJson, Long inboxId) {
        try {
            JsonNode root = objectMapper.readTree(dataJson);
            String sn = root.path("device_data").path("records").path("column_sn").asText(null);
            if (sn == null || sn.isBlank()) {
                return null;
            }
            return sn.trim();
        } catch (Exception e) {
            if (log.isDebugEnabled()) {
                log.debug("提取column_sn失败，按未知柱子加锁. inboxId={}, err={}", inboxId, e.getMessage());
            }
            return null;
        }
    }

}
