package com.lifotronic.coa.entity.Column;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Data;
import lombok.Getter;

import java.time.LocalDateTime;

@Data
@TableName("reports")
public class Report {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 层析柱序列号
     */
    private String columnSn;

    /**
     * 成品序列号
     */
    private String productSn;

    /**
     * 报告名称（如：色谱柱检验报告_COL-001_V1.0）
     */
    private String reportName;

    /**
     * 报告类型：CN-中文, EN-英文
     */
    private ReportType reportType;

    /**
     * 报告版本
     */
    private String version;

    /**
     * 存储路径（相对路径）
     */
    private String storagePath;

    /**
     * 文件名
     */
    private String fileName;

    /**
     * 文件大小（字节）
     */
    private Long fileSize;

    /**
     * 文件MD5
     */
    private String fileMd5;

    /**
     * 生成人
     */
    private String generatedBy;

    /**
     * 生成时间
     */
    private LocalDateTime generatedAt;

    /**
     * 下载次数
     */
    private Integer downloadCount;

    /**
     * 报告状态
     */
    private Status status;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    /**
     * 报告类型枚举
     */
    @Getter
    public enum ReportType {
        CN("CN", "中文报告"),
        EN("EN", "英文报告");

        @EnumValue
        @JsonValue
        private final String value;

        private final String description;

        ReportType(String value, String description) {
            this.value = value;
            this.description = description;
        }

    }

    /**
     * 报告状态枚举
     */
    @Getter
    public enum Status {
        GENERATED("GENERATED", "已生成"),
        DOWNLOADED("DOWNLOADED", "已下载");

        @EnumValue
        @JsonValue
        private final String value;

        private final String description;

        Status(String value, String description) {
            this.value = value;
            this.description = description;
        }
    }
}
