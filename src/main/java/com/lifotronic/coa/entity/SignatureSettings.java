package com.lifotronic.coa.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("signature_settings")
public class SignatureSettings {
    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("inspection_user_id")
    private String inspectionUserId;

    @TableField("inspection_signature_key")
    private String inspectionSignatureKey;

    @TableField("inspection_signature_key_en")
    private String inspectionSignatureKeyEn;

    @TableField("audit_user_id")
    private String auditUserId;

    @TableField("audit_signature_key")
    private String auditSignatureKey;

    @TableField("audit_signature_key_en")
    private String auditSignatureKeyEn;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
