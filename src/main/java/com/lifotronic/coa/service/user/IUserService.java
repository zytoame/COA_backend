package com.lifotronic.coa.service.user;

import com.baomidou.mybatisplus.extension.service.IService;
import com.lifotronic.coa.domain.dto.response.ApiResult;
import com.lifotronic.coa.entity.user.User;

public interface IUserService extends IService<User> {
    ApiResult login(String code, String state);

    ApiResult testLogin(String userId);

    ApiResult getUserInfo(String authHeader, String cookieToken);

    ApiResult refresh(String refreshToken);

    ApiResult logout(String authHeader, String cookieToken, String refreshToken);
}
