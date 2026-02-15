package com.lifotronic.coa.controller.test;

import com.lifotronic.coa.domain.dto.response.ApiResult;
import com.lifotronic.coa.domain.dto.GlycationDataDTO;
import com.lifotronic.coa.domain.dto.response.validation.ColumnValidationResult;
import com.lifotronic.coa.service.Column.IDeviceDataService;
import com.lifotronic.coa.service.Column.IColumnValidationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/device")
@RequiredArgsConstructor
@Tag(name = "设备数据管理", description = "设备数据接收、验证和处理接口")
public class DeviceDataController {

    private final IDeviceDataService deviceDataService;
    private final IColumnValidationService columnValidationService;

    @Operation(summary = "验证层析柱", description = "验证层析柱的各项指标是否合格")
    @PostMapping("/column/validate")
    public ApiResult validateColumn(@RequestBody GlycationDataDTO deviceData) {
        ColumnValidationResult result = columnValidationService.validateGlycationColumn(deviceData);
        return ApiResult.ok(result);
    }

    @Operation(summary = "接收设备数据", description = "接收并处理设备上传的检测数据")
    @PostMapping("/data")
    public ApiResult receiveDeviceData(@RequestBody String dataJson) {
        int len = dataJson == null ? 0 : dataJson.length();
        String topic = "glycation";
        log.info("接收到设备数据: topic={}, payloadLen={}", topic, len);
        deviceDataService.processDeviceData(dataJson, topic);
        return ApiResult.ok("设备数据接收成功");
    }

}
