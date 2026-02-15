package com.lifotronic.coa.domain.dto.request;

import lombok.Data;

@Data
public class OaAuthTokenRequest {
    private String userId;
    private Long timestamp;
    private String nonce;
    private String sign;
}
