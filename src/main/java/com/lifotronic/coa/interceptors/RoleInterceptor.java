package com.lifotronic.coa.interceptors;

import com.lifotronic.coa.common.exception.ForbiddenException;
import com.lifotronic.coa.entity.user.User;
import com.lifotronic.coa.service.user.IUserService;
import com.lifotronic.coa.utils.user.UserContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.servlet.HandlerInterceptor;

@RequiredArgsConstructor
public class RoleInterceptor implements HandlerInterceptor {
    private final IUserService userService;

    // 报告生成的相关接口
    private boolean isReportGenerateEndpoint(String path) {
        return path.startsWith("/api/report/generate")
                || path.startsWith("/api/report/tasks/generate")
                || path.startsWith("/api/report/tasks/generate-zip");
    }

    /**
     * 拦截器前置处理
     * @param request 请求
     * @param response 响应
     * @param handler 处理器
     * @return 是否继续执行
     */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String userId = UserContext.getUser();
        if (userId == null || userId.isEmpty()) {
            return true;
        }

        // 查询用户
        User user = userService.query().eq("userid", userId).one();
        if (user == null) {
            throw new ForbiddenException("用户不存在");
        }

        // 管理员直接通过
        if (user.isAdmin()) {
            return true;
        }

        String path = request.getRequestURI();
        String method = request.getMethod();

        // 用户信息和登出接口
        if (path.startsWith("/api/user/info") || path.startsWith("/api/user/logout")) {
            return true;
        }

        // 非报告接口
        if (!path.startsWith("/api/report")) {
            throw new ForbiddenException("无权限");
        }

        // 删除、更新、PATCH 请求
        if ("DELETE".equalsIgnoreCase(method) || "PUT".equalsIgnoreCase(method) || "PATCH".equalsIgnoreCase(method)) {
            throw new ForbiddenException("无权限");
        }

        // 报告生成接口
        if (isReportGenerateEndpoint(path)) {
            throw new ForbiddenException("无权限");
        }

        return true;
    }
}
