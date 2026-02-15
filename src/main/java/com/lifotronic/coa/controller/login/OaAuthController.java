package com.lifotronic.coa.controller.login;

import com.lifotronic.coa.domain.dto.request.OaAuthTokenRequest;
import com.lifotronic.coa.domain.dto.response.ApiResult;
import com.lifotronic.coa.service.user.IOaAuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController("oaAuthLoginController")
@RequestMapping("/api/oa/auth")
@RequiredArgsConstructor
@Tag(name = "OA认证", description = "OA 对接换取短期token")
public class OaAuthController {
    private final IOaAuthService oaAuthService;

    @PostMapping("/token")
    @Operation(summary = "OA换取短期Token")
    public ApiResult token(@RequestBody OaAuthTokenRequest request) {
        return oaAuthService.exchangeToken(request);
    }
}
