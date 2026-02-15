package com.lifotronic.coa.service.user.impl;

import com.lifotronic.coa.annotation.LogRecord;
import com.lifotronic.coa.config.oa.OaAuthProperties;
import com.lifotronic.coa.domain.dto.request.OaAuthTokenRequest;
import com.lifotronic.coa.domain.dto.response.ApiResult;
import com.lifotronic.coa.entity.user.User;
import com.lifotronic.coa.service.user.IOaAuthService;
import com.lifotronic.coa.service.user.IUserService;
import com.lifotronic.coa.service.user.IWeComService;
import com.lifotronic.coa.utils.auth.JwtTool;
import com.lifotronic.coa.utils.crypto.HmacSha256Util;
import com.lifotronic.coa.utils.redis.RedisUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static com.lifotronic.coa.common.constants.RedisConstants.KEY_USER_TOKEN;

@Slf4j
@Service
@RequiredArgsConstructor
public class OaAuthServiceImpl implements IOaAuthService {
    private static final String KEY_OA_NONCE = "oa:nonce:";

    private final OaAuthProperties properties;
    private final IUserService userService;
    private final IWeComService weComService;
    private final JwtTool jwtTool;
    private final RedisUtils redisUtils;

    @LogRecord(
            success = "OA认证成功，userId={#request.userId}",
            fail = "OA认证失败，userId={#request != null ? #request.userId : 'null'}",
            type = "AUTH",
            module = "OA",
            bizType = "OA_AUTH",
            bizNo = "#request != null ? #request.userId : 'null'"
    )
    @Override
    public ApiResult exchangeToken(OaAuthTokenRequest request) {
        try {
            // 1) 基础参数校验
            if (request == null
                    || !StringUtils.hasText(request.getUserId())
                    || request.getTimestamp() == null
                    || !StringUtils.hasText(request.getNonce())
                    || !StringUtils.hasText(request.getSign())) {
                log.warn("OA认证失败: 参数不完整");
                return ApiResult.fail("认证失败");
            }
            if (!StringUtils.hasText(properties.getSecret())) {
                log.error("OA认证失败: oa.auth.secret 未配置");
                return ApiResult.fail("认证失败");
            }

            // 2) 时间窗口校验（防止请求长期有效）
            long windowSeconds = properties.getTimestampWindowSeconds() == null ? 60L : properties.getTimestampWindowSeconds();
            long now = System.currentTimeMillis();
            long tsMs = request.getTimestamp();
            if (Math.abs(now - tsMs) > windowSeconds * 1000L) {
                log.warn("OA认证失败: 请求过期, userId={}, ts={}", request.getUserId(), request.getTimestamp());
                return ApiResult.fail("认证失败");
            }

            // 3) 签名校验（HMAC-SHA256）
            String content = request.getUserId() + "\n" + request.getTimestamp() + "\n" + request.getNonce();
            String expected = HmacSha256Util.hmacSha256Hex(properties.getSecret(), content);
            if (!expected.equalsIgnoreCase(request.getSign())) {
                log.warn("OA认证失败: 签名错误, userId={}", request.getUserId());
                return ApiResult.fail("认证失败");
            }

            // 4) 防重放（原子操作：同一个nonce只允许成功一次）
            String nonceKey = KEY_OA_NONCE + request.getUserId() + ":" + request.getNonce();
            Boolean ok = redisUtils.setIfAbsent(nonceKey, 1, windowSeconds, TimeUnit.SECONDS);
            if (ok == null || !ok) {
                log.warn("OA认证失败: 请求重复, userId={}, nonce={}", request.getUserId(), request.getNonce());
                return ApiResult.fail("认证失败");
            }

            // 5) 用户校验
            User user = userService.query().eq("userid", request.getUserId()).one();
            if (user == null) {
                // 用户不存在时，返回企业微信登录URL，由调用方（前端/中间页）自行跳转
                log.warn("OA认证失败: 用户不存在, userId={}", request.getUserId());

                ApiResult urlResult = weComService.generateQrCodeUrl("oa_auth:" + request.getUserId());
                if (urlResult == null || urlResult.getSuccess() == null || !urlResult.getSuccess() || urlResult.getData() == null) {
                    return ApiResult.fail("认证失败");
                }

                Map<String, Object> data = new HashMap<>();
                data.put("needWecomLogin", true);
                data.put("loginUrl", urlResult.getData());
                return new ApiResult(false, "需要企业微信登录", data, null);
            }

            // 6) 生成短期JWT，并写入服务端会话
            long ttlMinutes = properties.getTokenTtlMinutes() == null ? 10L : properties.getTokenTtlMinutes();
            String token = jwtTool.generateToken(request.getUserId(), Duration.ofMinutes(ttlMinutes));
            redisUtils.set(KEY_USER_TOKEN + token, request.getUserId(), ttlMinutes, TimeUnit.MINUTES);

            // 7) 审计日志
            log.info("OA认证成功: userId={}, ttlMinutes={}", request.getUserId(), ttlMinutes);

            Map<String, Object> result = new HashMap<>();
            result.put("token", token);
            result.put("userId", request.getUserId());
            result.put("expireTime", System.currentTimeMillis() + Duration.ofMinutes(ttlMinutes).toMillis());
            return ApiResult.ok(result);
        } catch (Exception e) {
            log.error("OA认证异常", e);
            return ApiResult.fail("认证失败");
        }
    }
}
