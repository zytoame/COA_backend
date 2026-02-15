package com.lifotronic.coa.controller;

import com.lifotronic.coa.config.machine.connection.DeviceConnectionManager;
import com.lifotronic.coa.config.machine.model.DeviceMachineConfig;
import com.lifotronic.coa.config.machine.model.MachineStatusView;
import com.lifotronic.coa.service.DeviceConfigService;
import com.lifotronic.coa.domain.dto.response.ApiResult;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/device-config")
@RequiredArgsConstructor
public class DeviceConfigController {

    private final DeviceConfigService deviceConfigService;
    private final DeviceConnectionManager deviceConnectionManager;

    @GetMapping("/machines")
    public ApiResult listMachines() {
        return ApiResult.ok(deviceConfigService.listMachines());
    }

    @PostMapping("/machines")
    public ApiResult createMachine(@RequestBody DeviceMachineConfig input) {
        return ApiResult.ok(deviceConfigService.createMachine(input));
    }

    @PutMapping("/machines/{id}")
    public ApiResult updateMachine(@PathVariable Long id, @RequestBody DeviceMachineConfig input) {
        return ApiResult.ok(deviceConfigService.updateMachine(id, input));
    }

    @DeleteMapping("/machines/{id}")
    public ApiResult deleteMachine(@PathVariable Long id) {
        deviceConnectionManager.disconnect(id);
        deviceConfigService.deleteMachine(id);
        return ApiResult.ok();
    }

    @PostMapping("/machines/{id}/connect")
    public ApiResult connect(@PathVariable Long id) {
        deviceConnectionManager.connect(id);
        return ApiResult.ok();
    }

    @PostMapping("/machines/{id}/disconnect")
    public ApiResult disconnect(@PathVariable Long id) {
        deviceConnectionManager.disconnect(id);
        return ApiResult.ok();
    }

    @GetMapping("/status")
    public ApiResult status() {
        List<MachineStatusView> list = deviceConnectionManager.listMachineStatus();
        return ApiResult.ok(list);
    }
}
