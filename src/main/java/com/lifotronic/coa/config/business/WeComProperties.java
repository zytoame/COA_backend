package com.lifotronic.coa.config.business;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.annotation.Validated;

/**
 * 企业微信配置属性
 */
@Data
@Configuration
@Validated
@ConfigurationProperties(prefix = "wecom")
public class WeComProperties {
    
    /**
     * 企业CorpID
     */
    @NotBlank
    private String corpId;

    /**
     * 服务商CorpSecret,Agent凭证密钥
     */
    @NotBlank
    private String corpSecret;

    /**
     * AgentId
     */
    @NotBlank
    private String agentId;


    /**
     * 回调Token
     */
    private String token;
    
    /**
     * 回调EncodingAESKey
     */
    private String encodingAesKey;
    
    /**
     * 重定向地址
     */
    private String redirectUrl;
    
    /**
     * Token过期时间（毫秒）
     */
    private Long expiresIn;
}

