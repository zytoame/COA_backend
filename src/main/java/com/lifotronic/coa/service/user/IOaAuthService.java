package com.lifotronic.coa.service.user;

import com.lifotronic.coa.domain.dto.request.OaAuthTokenRequest;
import com.lifotronic.coa.domain.dto.response.ApiResult;

public interface IOaAuthService {
    ApiResult exchangeToken(OaAuthTokenRequest request);
}
