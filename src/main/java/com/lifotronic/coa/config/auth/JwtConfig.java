package com.lifotronic.coa.config.auth;

import cn.hutool.crypto.SecureUtil;
import com.lifotronic.coa.utils.auth.JwtTool;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.security.KeyPair;

@Configuration
public class JwtConfig {
    @Bean
    public KeyPair keyPair() {
        return SecureUtil.generateKeyPair("RSA", 2048);
    }

    @Bean
    public JwtTool jwtTool(KeyPair keyPair){
        return new JwtTool(keyPair);
    }
}
