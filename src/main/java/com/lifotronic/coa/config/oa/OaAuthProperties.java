package com.lifotronic.coa.config.oa;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "oa.auth")
public class OaAuthProperties {
    private String secret;
    private Long tokenTtlMinutes;
    private Long timestampWindowSeconds;
}
