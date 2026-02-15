package com.lifotronic.coa.domain.dto.response;

import com.lifotronic.coa.entity.Column.Report;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 报告列表返回视图，携带层析柱基础信息字段
 */
@Data
public class ReportView {
    // 报告表字段
    private Long id;
    private String columnSn;
    private String productSn;
    private String reportName;
    private Report.ReportType reportType;
    private String fileName;
    private Long fileSize;
    private LocalDateTime generatedAt;
    private Integer downloadCount;
    private Report.Status status;

    // 层析柱字段
    private String aufnr;
    private String vbeln;
    private String mode;
    private LocalDate inspectionDate;
    private String columnStatus;
}
