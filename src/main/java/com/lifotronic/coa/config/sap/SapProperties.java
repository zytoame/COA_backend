package com.lifotronic.coa.config.sap;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "sap.config.destination.prod")
public class SapProperties {
    private String ashost;
    private String sysnr;
    private String client;
    private String user;
    private String passwd;
    private String systemID;

    private int poolCapacity;
    private int peakLimit;
}
