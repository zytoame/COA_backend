package com.lifotronic.coa.config.mqtt;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "spring.mqtt")
public class MqttProperties {

    private String url;
    private String clientId;
    private String subTopic;


    //TODO 参数设置
    private int qos = 1; //至少一次
    private int connectionTimeout = 30;
    private int keepAliveInterval = 60;
    private boolean autoReconnect = true;
    private boolean cleanSession = true;
}
