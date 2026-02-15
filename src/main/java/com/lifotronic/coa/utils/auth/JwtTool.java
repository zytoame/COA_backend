package com.lifotronic.coa.utils.auth;

import cn.hutool.core.exceptions.ValidateException;
import cn.hutool.jwt.JWT;
import cn.hutool.jwt.JWTValidator;
import cn.hutool.jwt.signers.JWTSigner;
import cn.hutool.jwt.signers.JWTSignerUtil;

import com.lifotronic.coa.common.exception.UnauthorizedException;
import org.springframework.stereotype.Component;


import java.security.KeyPair;
import java.time.Duration;
import java.util.Date;

/**
 * JWT工具类
 */
@Component
public class JwtTool {
    
    private final JWTSigner signer;

    public JwtTool(KeyPair keyPair){
        this.signer = JWTSignerUtil.createSigner("rs256",keyPair);
    }
    
    /**
     * 生成JWT Token
     * @param userId 用户ID（企业微信用户ID）
     * @return JWT Token
     */
    public String generateToken(String userId, Duration ttl) {
        return JWT.create()
                .setPayload("user",userId)
                .setExpiresAt(new Date(System.currentTimeMillis()+ttl.toMillis()))
                .setSigner(signer)
                .sign();
    }

    /**
     * 解析token
     */
    public String parseToken(String token) {
        //1. 验证token是否为空
        if(token == null || token.isEmpty()) {
            throw new UnauthorizedException("未登录");
        }
        // 如果包含Bearer前缀，需要移除
        if (token.startsWith("Bearer ")) {
            token = token.substring(7);
        }
        //2. 检验并解析jwt
        JWT jwt;
        try {
            jwt = JWT.of(token).setSigner(signer);
        } catch (Exception e) {
            throw new UnauthorizedException("无效的token", e);
        }
        //3. 验证token是否有效
        if(!jwt.verify()){
            //验证失败
            throw new UnauthorizedException("无效的token");
        }
        //4. 验证token是否过期
        try {
            JWTValidator.of(jwt).validateDate();
        } catch (ValidateException e) {
            throw new UnauthorizedException("token已经过期");
        }
        //数据格式校验
        Object userPayload = jwt.getPayload("user");
        if(userPayload == null){
            throw new UnauthorizedException("无效的token");
        }
        //数据解析
        try {
            // 支持String和Long类型的userId
            String userId = userPayload.toString();
            return userId;
        } catch (RuntimeException e) {
            throw new UnauthorizedException("无效的token");
        }
    }

}


