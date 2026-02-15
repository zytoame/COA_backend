package com.lifotronic.coa.config.web;

import cn.hutool.core.collection.CollUtil;
import com.lifotronic.coa.config.auth.AuthProperties;
import com.lifotronic.coa.interceptors.LoginInterceptor;
import com.lifotronic.coa.interceptors.RoleInterceptor;
import com.lifotronic.coa.service.user.IUserService;
import com.lifotronic.coa.utils.auth.JwtTool;
import com.lifotronic.coa.utils.redis.RedisUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

@Configuration
@RequiredArgsConstructor
@EnableConfigurationProperties(AuthProperties.class)
public class MvcConfig implements WebMvcConfigurer {
    private final JwtTool jwtTool;
    private final AuthProperties auth;
    private final RedisUtils redisUtils;
    private final IUserService userService;

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOriginPatterns("*")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS")
                .allowedHeaders("*")
                .allowCredentials(true)
                .maxAge(3600);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        LoginInterceptor loginInterceptor = new LoginInterceptor(jwtTool, redisUtils);
        InterceptorRegistration registration = registry.addInterceptor(loginInterceptor);
        RoleInterceptor roleInterceptor = new RoleInterceptor(userService);
        InterceptorRegistration roleRegistration = registry.addInterceptor(roleInterceptor);

        List<String> includePaths = auth.getIncludePaths();
        if (CollUtil.isNotEmpty(includePaths)) {
            registration.addPathPatterns(includePaths);
            roleRegistration.addPathPatterns(includePaths);
        }

        List<String> excludePaths = auth.getExcludePaths();
        if (CollUtil.isNotEmpty(excludePaths)) {
            registration.excludePathPatterns(excludePaths);
            roleRegistration.excludePathPatterns(excludePaths);
        }

        registration.excludePathPatterns("/error");
        roleRegistration.excludePathPatterns("/error");
    }
}
