package com.lifotronic.coa.controller.login;


import com.lifotronic.coa.common.constants.RedisConstants;
import com.lifotronic.coa.config.business.WeComProperties;
import com.lifotronic.coa.domain.dto.response.ApiResult;
import com.lifotronic.coa.domain.dto.response.auth.LoginResult;
import com.lifotronic.coa.service.user.IUserService;
import com.lifotronic.coa.service.user.IWeComService;
import com.lifotronic.coa.utils.auth.JwtTool;
import com.lifotronic.coa.utils.redis.RedisUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Slf4j
@RestController
@RequestMapping("/api/wecom/auth")
@Tag(name = "企业微信认证", description = "扫码登录、OAuth2授权等相关接口")
@RequiredArgsConstructor
public class WeComAuthController {

    private final IWeComService weComService;

    private final IUserService userService;

    private final JwtTool jwtTool;

    private final WeComProperties weComProperties;

    private final RedisUtils redisUtils;

    private static final String COOKIE_TOKEN_NAME = "COA_TOKEN";
    private static final String COOKIE_REFRESH_NAME = "COA_REFRESH";

    /**
     * 获取扫码登录URL
     */
    @Operation(summary = "获取扫码登录URL")
    @GetMapping("/web-login")
    public ApiResult getQrCodeUrl(@RequestParam String state) {
        return weComService.generateQrCodeUrl(state);
    }

    /**
     * 获取网页授权链接
     * @return 网页授权链接
     */
    @Operation(summary = "获取网页授权链接", description = "返回网页授权链接")
    @GetMapping("/oauth2/authorize")
    public ApiResult getOAuth2AuthorizeUrl(@RequestParam String redirectUri,
                                          @RequestParam(required = false) String state,
                                          @RequestParam(required = false) String scope) {
        return weComService.generateOAuth2AuthorizeUrl(redirectUri, state, scope);
    }


    /**
     * 企业微信回调接口（用于redirect_uri配置到后端时）
     */
    @Operation(summary = "企业微信回调", description = "接收企业微信回调的code，并重定向到前端callback页面")
    @GetMapping("/callback")
    public void callback(@RequestParam String code,
                         @RequestParam(required = false) String state,
                         HttpServletResponse response) {
        try {
            // 获取重定向地址
            String target = weComProperties.getRedirectUrl();
            if (target == null || target.isEmpty()) {
                response.sendError(500, "wecom.redirect-url 未配置");
                return;
            }

            // 编码参数
            String encodedCode = URLEncoder.encode(code, StandardCharsets.UTF_8);
            String encodedState = state == null ? "" : URLEncoder.encode(state, StandardCharsets.UTF_8);

            // 构建重定向URL
            String separator = target.contains("?") ? "&" : "?";
            String redirect = target + separator + "code=" + encodedCode;
            if (state != null && !state.isEmpty()) {
                redirect = redirect + "&state=" + encodedState;
            }

            response.sendRedirect(redirect);
        } catch (Exception e) {
            log.error("企业微信回调处理异常", e);
            try {
                response.sendError(500, "企业微信回调处理异常");
            } catch (Exception ignored) {
                // ignore
            }
        }
    }


    /**
     * 企业微信登录接口
     */
    @Operation(
            summary = "企业微信登录",
            description = "使用企业微信授权码进行登录"
    )
    @PostMapping("/login")
    public ApiResult login(@RequestParam String code,
                           @RequestParam(required = false) String state,
                           HttpServletResponse response) {
        ApiResult result = userService.login(code, state);
        if (result == null || result.getSuccess() == null || !result.getSuccess()) {
            return result;
        }

        if (result.getData() instanceof LoginResult loginResult) {
            String token = loginResult.getToken();
            if (token != null && !token.isEmpty()) {
                Cookie cookie = new Cookie(COOKIE_TOKEN_NAME, token);
                cookie.setHttpOnly(true);
                cookie.setPath("/");
                cookie.setMaxAge((int) Duration.ofDays(3).getSeconds());
                response.addCookie(cookie);
            }

            // refresh token：仅用于续期 access token，不暴露给前端 JS
            String userId = loginResult.getUserId();
            if (userId != null && !userId.isEmpty()) {
                int refreshDays = 30;
                String refreshToken = UUID.randomUUID().toString().replace("-", "");
                redisUtils.set(RedisConstants.KEY_REFRESH_TOKEN + refreshToken, userId, refreshDays, TimeUnit.DAYS);

                Cookie refreshCookie = new Cookie(COOKIE_REFRESH_NAME, refreshToken);
                refreshCookie.setHttpOnly(true);
                refreshCookie.setPath("/");
                refreshCookie.setMaxAge((int) Duration.ofDays(refreshDays).getSeconds());
                response.addCookie(refreshCookie);
            }
        }

        return result;
    }


    /**
     * 直接测试登录（仅用于开发测试）
     */
    @Operation(
            summary = "测试登录",
            description = "直接使用用户ID进行测试登录（仅开发环境使用）"
    )
    @PostMapping("/test-login")
    @ConditionalOnProperty(name = "app.feature.test-login", havingValue = "true")
    public ApiResult testLogin(@RequestParam String userId, HttpServletResponse response) {
        log.info("测试登录, userId: {}", userId);

        ApiResult result = userService.testLogin(userId);
        if (result == null || result.getSuccess() == null || !result.getSuccess()) {
            return result;
        }

        if (result.getData() instanceof LoginResult loginResult) {
            String token = loginResult.getToken();
            if (token != null && !token.isEmpty()) {
                Cookie cookie = new Cookie(COOKIE_TOKEN_NAME, token);
                cookie.setHttpOnly(true);
                cookie.setPath("/");
                cookie.setMaxAge((int) Duration.ofHours(2).getSeconds());
                response.addCookie(cookie);
            }

            // refresh token：仅用于续期 access token，不暴露给前端 JS
            String userId = loginResult.getUserId();
            if (userId != null && !userId.isEmpty()) {
                int refreshDays = 30;
                String refreshToken = UUID.randomUUID().toString().replace("-", "");
                redisUtils.set(RedisConstants.KEY_REFRESH_TOKEN + refreshToken, userId, refreshDays, TimeUnit.DAYS);

                Cookie refreshCookie = new Cookie(COOKIE_REFRESH_NAME, refreshToken);
                refreshCookie.setHttpOnly(true);
                refreshCookie.setPath("/");
                refreshCookie.setMaxAge((int) Duration.ofDays(refreshDays).getSeconds());
                response.addCookie(refreshCookie);
            }
        }

        return result;
    }

    /**
     * 验证token接口
     */
    @Operation(
            summary = "验证Token",
            description = "验证JWT Token的有效性"
    )
    @GetMapping("/verify-token")
    public ApiResult verifyToken(@RequestHeader(value = "Authorization", required = false) String authHeader,
                                 @CookieValue(value = COOKIE_TOKEN_NAME, required = false) String cookieToken) {
        String token = (authHeader != null && !authHeader.isEmpty()) ? authHeader : cookieToken;
        if (token == null || token.isEmpty()) {
            return ApiResult.fail("未登录");
        }

        String jwt = token;
        if (jwt.startsWith("Bearer ")) {
            jwt = jwt.substring(7);
        }
        if (jwt.isEmpty()) {
            return ApiResult.fail("未登录");
        }

        // 校验JWT本身
        String userId = jwtTool.parseToken(token);

        // 校验服务端会话（token是否仍存在）
        Boolean exists = redisUtils.hasKey(RedisConstants.KEY_USER_TOKEN + jwt);
        if (exists == null || !exists) {
            return ApiResult.fail("登录已失效");
        }

        Map<String, String> result = new HashMap<>();
        result.put("userId", userId);
        result.put("status", "valid");
        result.put("message", "token验证成功");
        return ApiResult.ok(result);
    }

}
