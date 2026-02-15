package com.lifotronic.coa.config.machine.connection;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lifotronic.coa.annotation.LogRecord;
import com.lifotronic.coa.config.mqtt.MqttMessageHandler;
import com.lifotronic.coa.config.mqtt.MqttProperties;
import com.lifotronic.coa.common.exception.BadRequestException;
import com.lifotronic.coa.config.machine.model.ConnectionMode;
import com.lifotronic.coa.config.machine.model.ConnectionStatus;
import com.lifotronic.coa.config.machine.model.DeviceMachineConfig;
import com.lifotronic.coa.config.machine.model.MachineStatusView;
import com.lifotronic.coa.service.DeviceConfigService;
import com.lifotronic.coa.service.Column.impl.DeviceDataServiceImpl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.time.Duration;

@Slf4j
@Service
@RequiredArgsConstructor
public class DeviceConnectionManager {

    private final DeviceConfigService deviceConfigService;

    private final DeviceDataServiceImpl deviceDataService;
    private final ObjectMapper objectMapper;

    private final MqttProperties mqttProperties;
    private final MqttMessageHandler mqttMessageHandler;

    @Value("${device-config.socket.retry-enabled:false}")
    private boolean socketRetryEnabled;

    @Value("${device-config.socket.retry-delay-seconds:5}")
    private long socketRetryDelaySeconds;

    @Value("${device-config.socket.connect-timeout-ms:5000}")
    private long socketConnectTimeoutMs;

    @Value("${device-config.socket.read-timeout-seconds:30}")
    private long socketReadTimeoutSeconds;

    @Value("${device-config.socket.idle-reconnect-seconds:600}")
    private long socketIdleReconnectSeconds;

    private final Map<Long, DeviceConnection> connections = new ConcurrentHashMap<>();

    @LogRecord(
        success = "成功连接设备: ID={#machineId}",
        fail = "连接设备失败: ID={#machineId}, err={#errorMsg}",
        type = "设备管理",
        module = "连接设备",
        recordParams = false
    )
    public void connect(Long machineId) {
        if (machineId == null) {
            throw new BadRequestException("机器id不能为空");
        }

        DeviceMachineConfig machine = deviceConfigService.getMachineOrThrow(machineId);

        connections.compute(machineId, (id, existing) -> {
            if (existing != null) {
                // 复用已有连接：如果正在重试，不会重复启动线程；如果已断开，会重新建立
                existing.connect();
                return existing;
            }
            DeviceConnection conn = buildConnection(machine);
            conn.connect();
            return conn;
        });
    }

    @LogRecord(
        success = "成功断开设备连接: ID={#machineId}",
        fail = "断开设备连接失败: ID={#machineId}, err={#errorMsg}",
        type = "设备管理",
        module = "断开设备连接",
        recordParams = false
    )
    public void disconnect(Long machineId) {
        if (machineId == null) {
            throw new BadRequestException("机器id不能为空");
        }
        DeviceConnection conn = connections.remove(machineId);
        if (conn == null) {
            return;
        }
        try {
            conn.disconnect();
        } catch (Exception e) {
            log.warn("断开连接失败: id={}, err={}", machineId, e.getMessage());
        }
    }

    public void disconnectAll() {
        List<Long> ids = new ArrayList<>(connections.keySet());
        for (Long id : ids) {
            disconnect(id);
        }
    }

    public ConnectionStatus getStatus(Long machineId) {
        DeviceConnection conn = connections.get(machineId);
        if (conn == null) {
            return ConnectionStatus.DISCONNECTED;
        }
        // 不要在这里移除连接：Socket 可能处于“断线重试中”，如果提前 remove，后续手动断开将无法停止重试线程
        return conn.getStatus();
    }

    public List<MachineStatusView> listMachineStatus() {
        List<DeviceMachineConfig> machines = deviceConfigService.listMachines();
        List<MachineStatusView> result = new ArrayList<>();

        for (DeviceMachineConfig m : machines) {
            MachineStatusView view = new MachineStatusView();
            view.setId(m.getId());
            view.setName(m.getName());
            view.setMode(m.getMode());
            view.setHost(m.getHost());
            view.setPort(m.getPort());
            DeviceConnection conn = connections.get(m.getId());
            view.setActive(conn != null);
            view.setStatus(conn == null ? ConnectionStatus.DISCONNECTED : conn.getStatus());
            result.add(view);
        }

        return result;
    }

    private DeviceConnection buildConnection(DeviceMachineConfig machine) {
        if (machine.getMode() == ConnectionMode.MQTT) {
            return new MqttDeviceConnection(machine, mqttProperties, mqttMessageHandler);
        }
        if (machine.getMode() == ConnectionMode.SOCKET) {
            return new SocketDeviceConnection(
                    machine,
                    deviceDataService,
                    objectMapper,
                    socketRetryEnabled,
                    Duration.ofSeconds(socketRetryDelaySeconds),
                    Duration.ofMillis(socketConnectTimeoutMs),
                    Duration.ofSeconds(socketReadTimeoutSeconds),
                    Duration.ofSeconds(socketIdleReconnectSeconds)
            );
        }
        throw new BadRequestException("未知连接模式: " + machine.getMode());
    }
}
