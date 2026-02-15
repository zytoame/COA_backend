package com.lifotronic.coa.controller.login;

import com.lifotronic.coa.domain.dto.response.ApiResult;
import com.lifotronic.coa.service.user.IUserService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController("loginUserController")
@RequestMapping("api/user")
@RequiredArgsConstructor
public class UserController {
    private final IUserService userService;

    private static final String COOKIE_TOKEN_NAME = "COA_TOKEN";
    private static final String COOKIE_REFRESH_NAME = "COA_REFRESH";

    @GetMapping("/info")
    @Operation(summary = "获取当前用户信息")
    public ApiResult getUserInfo(@RequestHeader(value = "Authorization", required = false) String authHeader,
                                 @CookieValue(value = COOKIE_TOKEN_NAME, required = false) String cookieToken) {
        return userService.getUserInfo(authHeader, cookieToken);
    }

    @PostMapping("/logout")
    @Operation(summary = "用户登出")
    public ApiResult logout(@RequestHeader(value = "Authorization", required = false) String authHeader,
                            @CookieValue(value = COOKIE_TOKEN_NAME, required = false) String cookieToken,
                            @CookieValue(value = COOKIE_REFRESH_NAME, required = false) String refreshToken,
                            HttpServletResponse response) {
        ApiResult result = userService.logout(authHeader, cookieToken, refreshToken);

        Cookie cookie = new Cookie(COOKIE_TOKEN_NAME, "");
        cookie.setHttpOnly(true);
        cookie.setPath("/");
        cookie.setMaxAge(0);
        response.addCookie(cookie);

        Cookie refreshCookie = new Cookie(COOKIE_REFRESH_NAME, "");
        refreshCookie.setHttpOnly(true);
        refreshCookie.setPath("/");
        refreshCookie.setMaxAge(0);
        response.addCookie(refreshCookie);

        return result;
    }

    @PostMapping("/refresh")
    @Operation(summary = "刷新Token")
    public ApiResult refresh(@CookieValue(value = COOKIE_REFRESH_NAME, required = false) String refreshToken,
                             HttpServletResponse response) {
        ApiResult result = userService.refresh(refreshToken);

        if (result != null && Boolean.TRUE.equals(result.getSuccess()) && result.getData() instanceof java.util.Map<?, ?> data) {
            Object newRefreshToken = data.get("refreshToken");
            Object refreshMaxAge = data.get("refreshMaxAgeSeconds");
            if (newRefreshToken != null) {
                int maxAge = -1;
                if (refreshMaxAge instanceof Number n) {
                    maxAge = n.intValue();
                }
                Cookie refreshCookie = new Cookie(COOKIE_REFRESH_NAME, String.valueOf(newRefreshToken));
                refreshCookie.setHttpOnly(true);
                refreshCookie.setPath("/");
                if (maxAge >= 0) {
                    refreshCookie.setMaxAge(maxAge);
                }
                response.addCookie(refreshCookie);
            }

            java.util.Map<String, Object> safe = new java.util.HashMap<>();
            safe.put("token", data.get("token"));
            safe.put("expireTime", data.get("expireTime"));
            return ApiResult.ok(safe);
        }

        return result;
    }
}
