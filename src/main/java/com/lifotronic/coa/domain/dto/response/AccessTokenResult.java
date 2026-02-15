package com.lifotronic.coa.domain.dto.response;

import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 企业微信token返回值
 */
@Data
@NoArgsConstructor
public class AccessTokenResult {
    private Integer errcode;
    private String errmsg;
    private String access_token;
    private Long expires_in;
}
