package com.lifotronic.coa.config.machine.model;

import lombok.Data;

@Data
public class DeviceMachineConfig {
    // 机器唯一ID（用于连接/断开/更新）
    private Long id;

    // 机器显示名称
    private String name;

    // 目标IP/域名
    private String host;

    // 目标端口
    private Integer port;

    // 连接模式：MQTT / SOCKET
    private ConnectionMode mode;
}
