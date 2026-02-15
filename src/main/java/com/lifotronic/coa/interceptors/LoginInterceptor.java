package com.lifotronic.coa.interceptors;

import com.lifotronic.coa.common.exception.UnauthorizedException;
import com.lifotronic.coa.common.constants.RedisConstants;
import com.lifotronic.coa.utils.auth.JwtTool;
import com.lifotronic.coa.utils.user.UserContext;
import com.lifotronic.coa.utils.redis.RedisUtils;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.servlet.HandlerInterceptor;

@Slf4j
@RequiredArgsConstructor
public class LoginInterceptor implements HandlerInterceptor {
    private final JwtTool jwtTool;
    private final RedisUtils redisUtils;

    private static final String COOKIE_TOKEN_NAME = "COA_TOKEN";

    /**
     * 从请求中提取token
     */
    private String extractToken(HttpServletRequest request) {
        String token = request.getHeader("Authorization");
        if (token != null && !token.isEmpty()) {
            return token;
        }

        Cookie[] cookies = request.getCookies();
        if (cookies == null || cookies.length == 0) {
            return null;
        }
        for (Cookie c : cookies) {
            if (COOKIE_TOKEN_NAME.equals(c.getName())) {
                return c.getValue();
            }
        }
        return null;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // 放行跨域预检请求
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String token = extractToken(request);
        String jwt = token;
        if (jwt != null && jwt.startsWith("Bearer ")) {
            jwt = jwt.substring(7);
        }

        // 1) 校验token本身是否合法
        String userId = jwtTool.parseToken(token);

        // 2) 校验token是否仍在服务端会话中（实现后端可控登录态）
        if (jwt == null || jwt.isEmpty()) {
            throw new UnauthorizedException("未登录");
        }
        Boolean exists = redisUtils.hasKey(RedisConstants.KEY_USER_TOKEN + jwt);
        if (exists == null || !exists) {
            throw new UnauthorizedException("登录已失效，请重新登录");
        }

        log.info("鉴权成功");
        //存入上下文
        UserContext.setUser(userId);
        //放行
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) throws Exception {
        //清理用户
        UserContext.removeUser();
    }
}
