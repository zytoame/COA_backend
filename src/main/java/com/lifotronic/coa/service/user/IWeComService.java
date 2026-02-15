package com.lifotronic.coa.service.user;

import com.alibaba.fastjson.JSONObject;
import com.lifotronic.coa.domain.dto.response.ApiResult;
import com.lifotronic.coa.domain.dto.response.auth.UserInfoResult;

/**
 * 企业微信服务接口
 */
public interface IWeComService {

    /**
     * 获取企业微信access_token
     * @return access_token
     */
    String getAccessToken();

    /**
     * 根据code获取用户userid
     * @param code 企业微信返回的code
     * @return 用户信息
     */
    JSONObject getUserByCode(String code);

    /**
     * 根据userid获取用户信息
     * @param userId 用户id
     * @return
     */
    UserInfoResult getUserInfoByUserId(String userId);

    /**
     * 生成扫码登录URL
     *
     * @param state 状态参数
     * @return 登录URL
     */
    ApiResult generateQrCodeUrl(String state);

    /**
     * 生成网页授权链接
     *
     * @param redirectUri 授权后重定向的回调链接地址
     * @param state       状态参数，重定向后会带上state参数
     * @param scope       应用授权作用域，snsapi_base或snsapi_privateinfo
     * @return 网页授权链接
     */
    ApiResult generateOAuth2AuthorizeUrl(String redirectUri, String state, String scope);
}

