package com.lifotronic.coa.service.user.impl;

import com.alibaba.fastjson.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lifotronic.coa.domain.dto.response.ApiResult;
import com.lifotronic.coa.domain.dto.response.auth.LoginResult;
import com.lifotronic.coa.domain.dto.response.auth.UserInfoResult;
import com.lifotronic.coa.entity.user.User;
import com.lifotronic.coa.mapper.user.UserMapper;
import com.lifotronic.coa.service.user.IUserService;
import com.lifotronic.coa.service.user.IWeComService;
import com.lifotronic.coa.utils.user.UserContext;
import com.lifotronic.coa.utils.auth.JwtTool;
import com.lifotronic.coa.utils.redis.RedisUtils;
import static com.lifotronic.coa.common.constants.RedisConstants.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements IUserService {
    private final IWeComService weComService;
    private final JwtTool jwtTool;
    private final RedisUtils redisUtils;

    // 提取token
    private String extractToken(String authHeader, String cookieToken) {
        if (authHeader != null && !authHeader.isEmpty()) {
            return authHeader;
        }
        return (cookieToken == null || cookieToken.isEmpty()) ? null : cookieToken;
    }

    // 标准化jwt
    private String normalizeJwt(String token) {
        if (token == null || token.isEmpty()) {
            return null;
        }
        if (token.startsWith("Bearer ")) {
            return token.substring(7);
        }
        return token;
    }

    @Override
    public ApiResult login(String code, String state) {
        // 1. 通过code获取用户信息
        JSONObject userResult = weComService.getUserByCode(code);
        String userId = userResult.getString("userid");

        // 2. 如果userid为空
        if (userId == null || userId.isEmpty()) {
            log.error("获取到的userId为空");
            return ApiResult.fail("获取用户信息失败");
        }

        log.info("获取到用户ID: {}", userId);
        User user = getUserByUserId(userId);
        if(user == null){
            // 3. 用户不存在，创建用户
            user = createUser(userId);
        }
        // 4. 获取用户详细信息并更新
        UserInfoResult userInfo = weComService.getUserInfoByUserId(userId);
        if (userInfo != null && userInfo.getErrcode() == 0) {
            updateUserInfo(user, userInfo);
        }

        // 5. 生成token
        String jwtToken = jwtTool.generateToken(userId, Duration.ofDays(3));
        // 6. 保存到Redis
        redisUtils.set(KEY_USER_TOKEN + jwtToken, userId, EXPIRE_USER_TOKEN);
        redisUtils.set(KEY_USER_INFO + userId, userInfo, EXPIRE_USER_INFO);
        // 7. 返回结果
        LoginResult loginResult = LoginResult.builder()
                .token(jwtToken)
                .userId(userId)
                .userName(user.getUsername())
                .expireTime(System.currentTimeMillis() + Duration.ofDays(3).toMillis())
                .build();

        return ApiResult.ok(loginResult);
    }

    @Override
    public ApiResult testLogin(String userId) {
        if (userId == null || userId.isEmpty()) {
            return ApiResult.fail("userId不能为空");
        }

        User user = getUserByUserId(userId);
        if (user == null) {
            // 测试登录不依赖企业微信接口，必要时创建一个最小用户用于联调
            user = new User();
            user.setUserid(userId);
            user.setRole(User.Role.CUSTOMER.getCode());
            user.setUsername("用户_" + userId);
            user.setCreatedAt(new Date());
            user.setUpdatedAt(new Date());
            save(user);
        }

        Duration ttl = Duration.ofHours(2);
        String jwtToken = jwtTool.generateToken(userId, ttl);

        // 写入服务端会话，确保 LoginInterceptor 能识别登录态
        redisUtils.set(KEY_USER_TOKEN + jwtToken, userId, ttl.toHours(), TimeUnit.HOURS);

        LoginResult loginResult = LoginResult.builder()
                .token(jwtToken)
                .userId(userId)
                .userName(user.getUsername())
                .expireTime(System.currentTimeMillis() + ttl.toMillis())
                .build();

        return ApiResult.ok(loginResult);
    }

    @Override
    public ApiResult getUserInfo(String authHeader, String cookieToken) {
        String userId = UserContext.getUser();
        if (userId == null || userId.isEmpty()) {
            String token = extractToken(authHeader, cookieToken);
            userId = String.valueOf(jwtTool.parseToken(token));
        }

        User user = query().eq("userid", userId).one();
        if (user == null) {
            return ApiResult.fail("用户不存在");
        }

        Map<String, Object> result = new HashMap<>();
        result.put("user", user);
        result.put("role", user.getRole());
        return ApiResult.ok(result);
    }

    @Override
    public ApiResult logout(String authHeader, String cookieToken, String refreshToken) {
        String token = extractToken(authHeader, cookieToken);
        String jwt = normalizeJwt(token);
        if (jwt != null && !jwt.isEmpty()) {
            redisUtils.delete(KEY_USER_TOKEN + jwt);
        }

        if (refreshToken != null && !refreshToken.isEmpty()) {
            redisUtils.delete(KEY_REFRESH_TOKEN + refreshToken);
        }
        return ApiResult.ok("登出成功");
    }

    @Override
    public ApiResult refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isEmpty()) {
            return ApiResult.fail("未登录");
        }

        Object userIdObj = redisUtils.get(KEY_REFRESH_TOKEN + refreshToken);
        if (userIdObj == null) {
            return ApiResult.fail("登录已失效，请重新登录");
        }
        String userId = String.valueOf(userIdObj);

        // 轮换 refresh token：旧的立刻失效
        redisUtils.delete(KEY_REFRESH_TOKEN + refreshToken);

        // access token 使用较短 TTL，降低泄露影响
        Duration accessTtl = Duration.ofMinutes(30);
        String newAccessToken = jwtTool.generateToken(userId, accessTtl);
        redisUtils.set(KEY_USER_TOKEN + newAccessToken, userId, accessTtl.toMinutes(), TimeUnit.MINUTES);

        // refresh token 使用较长 TTL，用于续期
        int refreshDays = 30;
        String newRefreshToken = UUID.randomUUID().toString().replace("-", "");
        redisUtils.set(KEY_REFRESH_TOKEN + newRefreshToken, userId, refreshDays, TimeUnit.DAYS);

        Map<String, Object> data = new HashMap<>();
        data.put("token", newAccessToken);
        data.put("expireTime", System.currentTimeMillis() + accessTtl.toMillis());
        data.put("refreshToken", newRefreshToken);
        data.put("refreshMaxAgeSeconds", Duration.ofDays(refreshDays).getSeconds());
        return ApiResult.ok(data);
    }

    /**
     * 根据用户ID查询用户 - 提取为独立方法便于测试
     */
    public User getUserByUserId(String userId) {
        QueryWrapper<User> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("userid", userId);
        return getOne(queryWrapper);
    }

    /**
     * 创建新用户
     */
    private User createUser(String userId) {
        User user = new User();
        user.setUserid(userId);
        user.setRole(User.Role.CUSTOMER.getCode());
        user.setCreatedAt(new Date());
        user.setUpdatedAt(new Date());

        // 获取用户详细信息
        try {
            UserInfoResult userInfo = weComService.getUserInfoByUserId(userId);
            if (userInfo != null && userInfo.getErrcode() == 0) {
                user.setUsername(userInfo.getUsername());
                user.setAvatar(userInfo.getAvatar());
            }
        } catch (Exception e) {
            log.warn("获取用户详细信息失败，使用默认信息: {}", userId, e);
            user.setUsername("用户_" + userId);
        }

        save(user);
        log.info("创建新用户成功: {}", userId);
        return user;
    }

    /**
     * 更新用户信息
     */
    private void updateUserInfo(User user, UserInfoResult userInfo) {
        boolean updated = false;

        if (userInfo.getAvatar() != null && !userInfo.getAvatar().equals(user.getAvatar())) {
            user.setAvatar(userInfo.getAvatar());
            updated = true;
        }

        if (updated) {
            user.setUpdatedAt(new Date());
            updateById(user);
            log.info("更新用户信息成功: {}", user.getUserid());
        }
    }
}
