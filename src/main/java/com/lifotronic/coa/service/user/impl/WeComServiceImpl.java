package com.lifotronic.coa.service.user.impl;

import com.alibaba.fastjson.JSONObject;
import com.lifotronic.coa.config.business.WeComProperties;
import com.lifotronic.coa.domain.dto.response.AccessTokenResult;
import com.lifotronic.coa.domain.dto.response.ApiResult;
import com.lifotronic.coa.domain.dto.response.auth.UserInfoResult;
import com.lifotronic.coa.utils.WeComUrl.WeChatUtils;
import com.lifotronic.coa.utils.log.JsonUtils;
import com.lifotronic.coa.service.user.IWeComService;
import com.lifotronic.coa.utils.redis.RedisUtils;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

import static com.lifotronic.coa.common.constants.RedisConstants.*;

/**
 * 企业微信服务实现类
 */
@Slf4j
@Service
public class WeComServiceImpl implements IWeComService {

    private final WeComProperties weComProperties;

    private final RestTemplate restTemplate;

    private final RedisUtils redisUtils;

    private final JsonUtils jsonUtils;

    public WeComServiceImpl(WeComProperties weComProperties, RestTemplate restTemplate, RedisUtils redisUtils, JsonUtils jsonUtils) {
        this.weComProperties = weComProperties;
        this.restTemplate = restTemplate;
        this.redisUtils = redisUtils;
        this.jsonUtils = jsonUtils;
    }

    private void clearCachedAccessToken() {
        try {
            redisUtils.delete(KEY_ACCESS_TOKEN);
        } catch (Exception e) {
            // ignore
        }
    }

    private boolean isAccessTokenExpired(JSONObject result) {
        if (result == null) {
            return false;
        }
        Integer errcode = result.getInteger("errcode");
        return errcode != null && errcode == 42001;
    }

    private JSONObject requestUserByCode(String accessToken, String code) {
        String url = WeChatUtils.USER_BY_CODE_URL
                .replace("{access_token}", accessToken)
                .replace("{code}", code);
        log.info("url: {}", url);
        ResponseEntity<JSONObject> response = restTemplate.getForEntity(url, JSONObject.class);
        JSONObject result = response.getBody();
        log.info("用户信息响应: {}", result);
        return result;
    }

    @Override
    public String getAccessToken() {
        // 先从Redis获取access_token
        Object tokenObj = redisUtils.get(KEY_ACCESS_TOKEN);
        if (tokenObj != null) {
            String accessToken = tokenObj.toString();
            if (!accessToken.isEmpty()) {
                return accessToken;
            }
        }

        // 从企业微信获取access_token
        try {
            String url = WeChatUtils.ACCESS_TOKEN_URL
                    .replace("{corpid}", weComProperties.getCorpId())
                    .replace("{corpsecret}", weComProperties.getCorpSecret());

            ResponseEntity<AccessTokenResult> response = restTemplate.getForEntity(url, AccessTokenResult.class);
            AccessTokenResult result = response.getBody();

            if (result != null && result.getErrcode() != null && result.getErrcode() == 0) {
                String accessToken = result.getAccess_token();
                log.info("<UNK>accessToken:{}", accessToken);
                // 将access_token存入Redis，过期时间设置为7200秒（企业微信默认有效期）
                long expiresIn = result.getExpires_in() != null ? result.getExpires_in() : 7200;
                long cacheSeconds = Math.max(60L, expiresIn - 60L);
                redisUtils.set(KEY_ACCESS_TOKEN, accessToken, cacheSeconds, TimeUnit.SECONDS);
                log.info("获取企业微信access_token成功，有效期: {}秒", expiresIn);
                return accessToken;
            } else {
                log.error("获取企业微信access_token失败: errcode={}, errmsg={}",
                        result != null ? result.getErrcode() : "null",
                        result != null ? result.getErrmsg() : "null");
                throw new RuntimeException("获取企业微信access_token失败");
            }
        } catch (Exception e) {
            log.error("获取企业微信access_token异常", e);
            throw new RuntimeException("获取企业微信access_token异常: " + e.getMessage(), e);
        }
    }

    @Override
    public JSONObject getUserByCode(String code) {
        if (code == null || code.isEmpty()) {
            throw new IllegalArgumentException("code不能为空");
        }
        log.info("<UNK>code<UNK>: {}", code);

        try {
            String accessToken = getAccessToken();
            JSONObject result = requestUserByCode(accessToken, code);

            if (isAccessTokenExpired(result)) {
                clearCachedAccessToken();
                accessToken = getAccessToken();
                result = requestUserByCode(accessToken, code);
            }

            if (result != null) {
                // 兼容企业微信返回字段大小写差异：UserId/userid/openid/external_userid/externalUserId
                String userId = result.getString("UserId");
                if (userId == null || userId.isEmpty()) {
                    userId = result.getString("userid");
                }
                if (userId == null || userId.isEmpty()) {
                    userId = result.getString("openid");
                }
                if (userId == null || userId.isEmpty()) {
                    userId = result.getString("external_userid");
                }
                if (userId == null || userId.isEmpty()) {
                    userId = result.getString("externalUserId");
                }

                if (userId == null || userId.isEmpty()) {
                    throw new RuntimeException(
                            "获取userid成功但为空：可能不是企业成员/未在应用可见范围，或返回字段为openid/external_userid；响应="
                                    + jsonUtils.truncateErrorMessage(String.valueOf(result))
                    );
                }
                log.info("获取userid成功: userId={}", userId);

                // 统一回填字段，避免上层只读取 userid（小写）导致取不到值
                result.put("userid", userId);
                return result;
            }
        } catch (Exception e) {
            log.error("获取userid异常: code={}", code, e);
            throw new RuntimeException("获取userid异常: " + e.getMessage(), e);
        }
        return new JSONObject();
    }

    @Override
    public UserInfoResult getUserInfoByUserId(String userId) {
        if(userId == null || userId.isEmpty()) {
            throw new IllegalArgumentException("userId不能为空");
        }
        try {
            String accessToken = getAccessToken();
            String url = WeChatUtils.USER_INFO_URL
                    .replace("{access_token}", accessToken)
                    .replace("{userId}", userId);

            ResponseEntity<String> response = restTemplate.getForEntity(url, String.class);
            String body = response.getBody();
            UserInfoResult result = jsonUtils.fromJson(body, UserInfoResult.class);
            if (result == null) {
                throw new RuntimeException("获取用户信息失败，响应无法解析: " + jsonUtils.truncateErrorMessage(body));
            }
            return result;
        } catch (Exception e) {
            log.error("获取用户信息异常: userId={}", userId, e);
            throw new RuntimeException("获取用户信息异常: " + e.getMessage(), e);
        }       
    }

    @Override
    public ApiResult generateQrCodeUrl(String state) {
        try {
            String redirectUri = URLEncoder.encode(weComProperties.getRedirectUrl(), StandardCharsets.UTF_8);
            String url = WeChatUtils.QR_CODE_LOGIN_URL
                    .replace("{corpid}", weComProperties.getCorpId())
                    .replace("{agentid}", weComProperties.getAgentId())
                    .replace("{redirect_uri}", redirectUri)
                    .replace("{state}", state != null ? state : "web_login");
            log.info("生成企业微信扫码登录URL: state={}", state);
            return ApiResult.ok(url);
        } catch (Exception e) {
            log.error("生成企业微信扫码登录URL异常", e);
            throw new RuntimeException("生成企业微信扫码登录URL异常: " + e.getMessage(), e);
        }
    }

    @Override
    public ApiResult generateOAuth2AuthorizeUrl(String redirectUri, String state, String scope) {
        try {
            // 对redirect_uri进行URL编码
            String encodedRedirectUri = URLEncoder.encode(redirectUri != null ? redirectUri : weComProperties.getRedirectUrl(), StandardCharsets.UTF_8);
            
            // 默认使用snsapi_base（静默授权）
            String authScope = (scope != null && !scope.isEmpty()) ? scope : "snsapi_base";
            
            // 默认state为空字符串
            String authStateRaw = state != null ? state : "";
            // state 会回传到 redirect_uri，必须进行 URL 编码，避免出现 '|' 等非法字符导致 Tomcat 解析请求行报 400
            String authState = URLEncoder.encode(authStateRaw, StandardCharsets.UTF_8);
            
            String url = WeChatUtils.OAUTH2_AUTHORIZE_URL
                    .replace("{corpid}", weComProperties.getCorpId())
                    .replace("{redirect_uri}", encodedRedirectUri)
                    .replace("{scope}", authScope)
                    .replace("{state}", authState)
                    .replace("{agentid}", weComProperties.getAgentId());
            
            log.info("生成企业微信网页授权链接: redirectUri={}, state={}, scope={}", redirectUri, authStateRaw, authScope);
            return ApiResult.ok(url);
        } catch (Exception e) {
            log.error("生成企业微信网页授权链接异常", e);
            throw new RuntimeException("生成企业微信网页授权链接异常: " + e.getMessage(), e);
        }
    }
}

