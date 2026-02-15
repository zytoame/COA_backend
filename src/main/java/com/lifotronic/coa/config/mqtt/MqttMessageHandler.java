package com.lifotronic.coa.config.mqtt;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lifotronic.coa.service.Column.impl.DeviceDataServiceImpl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class MqttMessageHandler {
    private final DeviceDataServiceImpl deviceDataService;
    private final ObjectMapper objectMapper;

    /**
     * 处理MQTT消息事件
     */
    public void handleMqttMessage(MqttMessageEvent event) {
        String topic = event.getTopic();
        String payload = event.getPayload();

        log.debug("处理 MQTT 消息: topic={}", topic);

        // 检查消息是否为空
        if (payload == null || payload.trim().isEmpty()) {
            log.warn("收到空消息，主题: {}", topic);
            return;
        }

        // 记录原始消息（用于调试）
        log.debug("原始消息内容: {}", payload);

        try {
            deviceDataService.processDeviceData(payload, topic);
        } catch (Exception e) {
            log.error("MQTT消息处理失败: topic={}", topic, e);
        }
    }



}
