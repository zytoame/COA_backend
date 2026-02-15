package com.lifotronic.coa.config.machine.connection;

import com.lifotronic.coa.config.mqtt.MqttMessageEvent;
import com.lifotronic.coa.config.mqtt.MqttMessageHandler;
import com.lifotronic.coa.config.mqtt.MqttProperties;
import com.lifotronic.coa.config.machine.model.ConnectionMode;
import com.lifotronic.coa.config.machine.model.ConnectionStatus;
import com.lifotronic.coa.config.machine.model.DeviceMachineConfig;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.MqttCallback;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.springframework.util.StringUtils;

import java.util.concurrent.atomic.AtomicReference;

@Slf4j
public class MqttDeviceConnection implements DeviceConnection, MqttCallback {

    private final DeviceMachineConfig machine;
    private final MqttProperties mqttProperties;
    private final MqttMessageHandler mqttMessageHandler;

    private final AtomicReference<ConnectionStatus> status = new AtomicReference<>(ConnectionStatus.DISCONNECTED);

    @Getter
    private volatile MqttClient client;

    public MqttDeviceConnection(DeviceMachineConfig machine, MqttProperties mqttProperties, MqttMessageHandler mqttMessageHandler) {
        this.machine = machine;
        this.mqttProperties = mqttProperties;
        this.mqttMessageHandler = mqttMessageHandler;
    }

    @Override
    public synchronized void connect() {
        if (status.get() == ConnectionStatus.CONNECTED) {
            return;
        }

        try {
            String url = buildMqttUrl(machine);
            String clientId = "coa-" + machine.getId();

            MqttClient mqttClient = new MqttClient(url, clientId, new MemoryPersistence());
            mqttClient.setCallback(this);

            MqttConnectOptions options = new MqttConnectOptions();
            options.setCleanSession(mqttProperties.isCleanSession());
            options.setAutomaticReconnect(mqttProperties.isAutoReconnect());
            options.setConnectionTimeout(mqttProperties.getConnectionTimeout());
            options.setKeepAliveInterval(mqttProperties.getKeepAliveInterval());

            mqttClient.connect(options);

            this.client = mqttClient;
            this.status.set(ConnectionStatus.CONNECTED);

            subscribeTopics(mqttClient);

            log.info("MQTT连接成功: id={}, name={}, url={}", machine.getId(), machine.getName(), url);
        } catch (Exception e) {
            this.status.set(ConnectionStatus.DISCONNECTED);
            log.warn("MQTT连接失败: id={}, name={}, err={}", machine.getId(), machine.getName(), e.getMessage());
            throw new RuntimeException("MQTT连接失败: " + e.getMessage(), e);
        }
    }

    @Override
    public synchronized void disconnect() {
        MqttClient c = this.client;
        this.client = null;
        this.status.set(ConnectionStatus.DISCONNECTED);

        if (c == null) {
            return;
        }

        try {
            if (c.isConnected()) {
                c.disconnect();
            }
        } catch (Exception ignore) {
        }
        try {
            c.close();
        } catch (Exception ignore) {
        }

        log.info("MQTT已断开: id={}, name={}", machine.getId(), machine.getName());
    }

    @Override
    public ConnectionStatus getStatus() {
        MqttClient c = this.client;
        if (c != null && c.isConnected()) {
            status.set(ConnectionStatus.CONNECTED);
        } else {
            status.set(ConnectionStatus.DISCONNECTED);
        }
        return status.get();
    }

    @Override
    public ConnectionMode getMode() {
        return ConnectionMode.MQTT;
    }

    @Override
    public void connectionLost(Throwable cause) {
        status.set(ConnectionStatus.DISCONNECTED);
        log.warn("MQTT连接丢失: id={}, name={}, err={}", machine.getId(), machine.getName(), cause == null ? null : cause.getMessage());
    }

    @Override
    public void messageArrived(String topic, MqttMessage message) {
        try {
            String payload = new String(message.getPayload());
            if (log.isDebugEnabled()) {
                int len = payload == null ? 0 : payload.length();
                log.debug("MQTT收到消息: id={}, topic={}, qos={}, payloadLen={}", machine.getId(), topic, message.getQos(), len);
            }
            mqttMessageHandler.handleMqttMessage(new MqttMessageEvent(this, topic, payload, message.getQos()));
        } catch (Exception e) {
            log.warn("MQTT消息处理失败: id={}, topic={}, err={}", machine.getId(), topic, e.getMessage(), e);
        }
    }

    @Override
    public void deliveryComplete(IMqttDeliveryToken token) {
    }

    private void subscribeTopics(MqttClient mqttClient) throws MqttException {
        if (!StringUtils.hasText(mqttProperties.getSubTopic())) {
            return;
        }
        String[] topics = mqttProperties.getSubTopic().split(",");
        for (String t : topics) {
            String topic = t == null ? "" : t.trim();
            if (!topic.isEmpty()) {
                mqttClient.subscribe(topic, mqttProperties.getQos());
            }
        }
    }

    private String buildMqttUrl(DeviceMachineConfig machine) {
        String host = machine.getHost();
        Integer port = machine.getPort();
        return "tcp://" + host + ":" + port;
    }
}
