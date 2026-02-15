package com.lifotronic.coa.utils.WeComUrl;

/**
 * 企业微信工具类
 */
public class WeChatUtils {

    // 扫码登录URL
    public final static String QR_CODE_LOGIN_URL = "https://open.work.weixin.qq.com/wwopen/sso/qrConnect?appid={corpid}&agentid={agentid}&redirect_uri={redirect_uri}&state={state}";
    
    // 自建应用获取access_token
    public final static String ACCESS_TOKEN_URL = "https://qyapi.weixin.qq.com/cgi-bin/gettoken?corpid={corpid}&corpsecret={corpsecret}";
    
    // 自建应用获取用户信息（通过code）
    public final static String USER_BY_CODE_URL = "https://qyapi.weixin.qq.com/cgi-bin/user/getuserinfo?access_token={access_token}&code={code}";
    
    // 网页授权链接
    public final static String OAUTH2_AUTHORIZE_URL = "https://open.weixin.qq.com/connect/oauth2/authorize?appid={corpid}&redirect_uri={redirect_uri}&response_type=code&scope={scope}&state={state}&agentid={agentid}#wechat_redirect";
    
    // 获取用户信息（通过userId）
    public final static String USER_INFO_URL = "https://qyapi.weixin.qq.com/cgi-bin/user/get?access_token={access_token}&userid={userId}";
    
}
