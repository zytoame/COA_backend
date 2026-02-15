package com.lifotronic.coa.entity.Column;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 试剂信息表
 */
@Data
@TableName("reagent_info")
public class ReagentInfo {
    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("column_sn")
    private String columnSn;

    @TableField("reagent_type")
    private String reagentType;

    @TableField("reagent_batch_no")
    private String reagentBatchNo;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
