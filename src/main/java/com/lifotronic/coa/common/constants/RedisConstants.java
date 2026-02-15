package com.lifotronic.coa.common.constants;

public class RedisConstants {
    public static final String KEY_ACCESS_TOKEN = "wecom:access_token";

    public static final String KEY_USER_TOKEN = "user:token:";
    public static final String KEY_REFRESH_TOKEN = "user:refresh:";
    public static final String KEY_USER_INFO = "user:info:";

    // 过期时间常量
    public static final long EXPIRE_USER_TOKEN = 3L; // 3天
    public static final long EXPIRE_USER_INFO = 7L; // 7天

}
