package com.lifotronic.coa.controller;

import com.lifotronic.coa.domain.dto.response.ApiResult;
import com.lifotronic.coa.entity.SignatureSettings;
import com.lifotronic.coa.service.signature.ISignatureSettingsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Getter;
import lombok.Setter;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/signature-settings")
@Tag(name = "签名配置")
public class SignatureSettingsController {

    private final ISignatureSettingsService signatureSettingsService;

    public SignatureSettingsController(ISignatureSettingsService signatureSettingsService) {
        this.signatureSettingsService = signatureSettingsService;
    }

    @GetMapping
    @Operation(summary = "获取全局签名配置")
    public ApiResult getSettings() {
        SignatureSettings settings = signatureSettingsService.getSettings();
        return ApiResult.ok(settings);
    }

    @PostMapping
    @Operation(summary = "更新检验员/审核员中文签名配置")
    public ApiResult updateSettings(@RequestBody UpdateRequest request) {
        if (request == null || request.getRole() == null || request.getUserId() == null) {
            return ApiResult.fail("role和userId不能为空");
        }
        SignatureSettings updated;
        switch (request.getRole()) {
            case INSPECTION:
                updated = signatureSettingsService.updateInspectionUser(request.getUserId());
                break;
            case AUDIT:
                updated = signatureSettingsService.updateAuditUser(request.getUserId());
                break;
            default:
                return ApiResult.fail("不支持的role");
        }
        return ApiResult.ok(updated);
    }

    @PostMapping(value = "/signature-en", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "上传英文签名图片（PNG）")
    public ApiResult uploadEnglishSignature(@RequestParam("role") UpdateRequest.Role role,
                                            @RequestPart("file") MultipartFile file) throws Exception {
        if (role == null) {
            return ApiResult.fail("role不能为空");
        }
        if (file == null || file.isEmpty()) {
            return ApiResult.fail("文件不能为空");
        }
        SignatureSettings updated;
        switch (role) {
            case INSPECTION:
                updated = signatureSettingsService.updateInspectionSignatureEn(file.getBytes());
                break;
            case AUDIT:
                updated = signatureSettingsService.updateAuditSignatureEn(file.getBytes());
                break;
            default:
                return ApiResult.fail("不支持的role");
        }
        return ApiResult.ok(updated);
    }

    @Setter
    @Getter
    public static class UpdateRequest {
        private Role role;
        private String userId;

        public enum Role {
            INSPECTION,
            AUDIT
        }
    }
}
