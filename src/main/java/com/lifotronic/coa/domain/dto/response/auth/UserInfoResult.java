package com.lifotronic.coa.domain.dto.response.auth;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import lombok.Data;

@Data
public class UserInfoResult {
    private Integer errcode;
    private String errmsg;
    @JsonProperty("userid")
    private String userId;
    @JsonProperty("name")
    private String username;
    private String mobile;
    private List<Long> department;
    private String email;
    private String avatar;
}
