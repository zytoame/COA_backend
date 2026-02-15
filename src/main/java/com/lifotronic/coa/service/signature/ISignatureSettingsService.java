package com.lifotronic.coa.service.signature;

import com.lifotronic.coa.entity.SignatureSettings;
import com.baomidou.mybatisplus.extension.service.IService;

public interface ISignatureSettingsService extends IService<SignatureSettings> {
    SignatureSettings getSettings();

    SignatureSettings updateInspectionUser(String userId);

    SignatureSettings updateAuditUser(String userId);

    SignatureSettings updateInspectionSignatureEn(byte[] pngBytes);

    SignatureSettings updateAuditSignatureEn(byte[] pngBytes);
}
