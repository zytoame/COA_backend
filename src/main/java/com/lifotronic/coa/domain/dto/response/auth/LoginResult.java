package com.lifotronic.coa.domain.dto.response.auth;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoginResult {
    private String token;
    private String userId;
    private String userName;
    private Long expireTime;
    private String avatar;
    private String email;
}
