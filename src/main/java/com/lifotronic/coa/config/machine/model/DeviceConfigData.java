package com.lifotronic.coa.config.machine.model;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class DeviceConfigData {
    // 机器配置列表
    private List<DeviceMachineConfig> machines = new ArrayList<>();
}
