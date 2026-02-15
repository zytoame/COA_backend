package com.lifotronic.coa.config.mqtt;

import lombok.Getter;
import org.springframework.context.ApplicationEvent;

@Getter
public class MqttMessageEvent extends ApplicationEvent {
    private final String topic;
    private final String payload;
    private final int qos;
    //private final long timestamp;

    public MqttMessageEvent(Object source, String topic, String payload, int qos) {
        super(source);
        this.topic = topic;
        this.payload = payload;
        this.qos = qos;
        //this.timestamp = System.currentTimeMillis();
    }
}
