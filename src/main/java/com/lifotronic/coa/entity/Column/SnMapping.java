package com.lifotronic.coa.entity.Column;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sn_mapping")
public class SnMapping {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 自编序列号
     */
    @TableField("column_sn")
    private String columnSn;

    /**
     * 成品序列号
     */
    @TableField("product_sn")
    private String productSn;

    /**
     * 工单号（AUFNR）
     */
    @TableField("aufnr")
    private String aufnr;

     @TableField("batch_id")
     private String batchId;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
