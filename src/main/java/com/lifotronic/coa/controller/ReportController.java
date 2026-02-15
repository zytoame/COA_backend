package com.lifotronic.coa.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lifotronic.coa.domain.dto.response.ReportView;
import com.lifotronic.coa.entity.Column.Report;
import com.lifotronic.coa.entity.Column.ChromatographyColumn;
import com.lifotronic.coa.service.Column.IChromatographyColumnService;
import com.lifotronic.coa.service.report.IReportService;
import com.lifotronic.coa.service.report.IReportTaskService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/report")
@Tag(name = "报告管理")
public class ReportController {
    private final IReportService reportService;
    private final IReportTaskService reportTaskService;
    private final IChromatographyColumnService chromatographyColumnService;

    private String buildReportFileName(String columnSn) {
        ChromatographyColumn column = chromatographyColumnService.getChromatographyColumn(columnSn);
        if (column == null) {
            // 兼容前端传 productSn 的情况
            column = chromatographyColumnService.list(new LambdaQueryWrapper<ChromatographyColumn>()
                    .eq(ChromatographyColumn::getProductSn, columnSn)
                    .orderByDesc(ChromatographyColumn::getUpdatedAt)
                    .last("limit 1"))
                    .stream().findFirst().orElse(null);
        }
        return (column != null && StringUtils.hasText(column.getProductSn()))
                ? column.getProductSn() + ".pdf"
                : columnSn + ".pdf";
    }

    @PostMapping("/generate")
    @Operation(summary = "生成层析柱报告")
    public ResponseEntity<byte[]> generateReport(@RequestBody ReportRequest request) throws Exception {
        byte[] reportContent = reportService.generateChromatographyReport(request.getColumnSn(), request.getMode());

        String fileName = buildReportFileName(request.getColumnSn());

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .body(reportContent);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除报告")
    public Map<String, Object> deleteReport(@PathVariable("id") Long id) {
        reportService.deleteReport(id);
        return Map.of("success", true);
    }

    @PostMapping("/generate/backup-overwrite")
    @Operation(summary = "生成层析柱报告（备份后覆盖）")
    public ResponseEntity<byte[]> generateReportBackupOverwrite(@RequestBody ReportRequest request) throws Exception {
        byte[] reportContent = reportService.generateChromatographyReport(request.getColumnSn(), "BACKUP_OVERWRITE");
        String fileName = buildReportFileName(request.getColumnSn());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .body(reportContent);
    }

    @PostMapping("/generate/overwrite")
    @Operation(summary = "生成层析柱报告（仅覆盖）")
    public ResponseEntity<byte[]> generateReportOverwrite(@RequestBody ReportRequest request) throws Exception {
        byte[] reportContent = reportService.generateChromatographyReport(request.getColumnSn(), "OVERWRITE_ONLY");
        String fileName = buildReportFileName(request.getColumnSn());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .body(reportContent);
    }

    @PostMapping("/generate/purge-overwrite")
    @Operation(summary = "生成层析柱报告（清空历史后覆盖）")
    public ResponseEntity<byte[]> generateReportPurgeOverwrite(@RequestBody ReportRequest request) throws Exception {
        byte[] reportContent = reportService.generateChromatographyReport(request.getColumnSn(), "PURGE_AND_OVERWRITE");
        String fileName = buildReportFileName(request.getColumnSn());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .body(reportContent);
    }

    @PostMapping("/tasks/generate")
    @Operation(summary = "提交批量生成报告任务（异步）")
    public Map<String, Object> submitGenerateOnlyTask(@RequestBody Object body) {
        if (body instanceof List) {
            List<String> sns = (List<String>) body;
            return reportTaskService.submitGenerateOnlyTask(sns,null);
        }
        if (body instanceof Map) {
            Map<String, Object> m = (Map<String, Object>) body;
            Object snsObj = m.get("columnSns");
            String mode = m.get("mode") == null ? null : String.valueOf(m.get("mode"));
            if (!(snsObj instanceof List)) {
                throw new IllegalArgumentException("columnSns不能为空");
            }
            List<String> sns = (List<String>) snsObj;
            return reportTaskService.submitGenerateOnlyTask(sns, mode);
        }
        throw new IllegalArgumentException("不支持的请求体");
    }

    @PostMapping("/tasks/generate/backup-overwrite")
    @Operation(summary = "提交批量生成报告任务（异步，备份后覆盖）")
    public Map<String, Object> submitGenerateOnlyTaskBackupOverwrite(@RequestBody List<String> sns) {
        return reportTaskService.submitGenerateOnlyTask(sns, "BACKUP_OVERWRITE");
    }

    @PostMapping("/tasks/generate/overwrite")
    @Operation(summary = "提交批量生成报告任务（异步，仅覆盖）")
    public Map<String, Object> submitGenerateOnlyTaskOverwrite(@RequestBody List<String> sns) {
        return reportTaskService.submitGenerateOnlyTask(sns, "OVERWRITE_ONLY");
    }

    @PostMapping("/tasks/generate/purge-overwrite")
    @Operation(summary = "提交批量生成报告任务（异步，清空历史后覆盖）")
    public Map<String, Object> submitGenerateOnlyTaskPurgeOverwrite(@RequestBody List<String> sns) {
        return reportTaskService.submitGenerateOnlyTask(sns, "PURGE_AND_OVERWRITE");
    }

    @PostMapping("/tasks/generate-zip")
    @Operation(summary = "提交批量生成并打包ZIP任务（异步）")
    public Map<String, Object> submitGenerateZipTask(@RequestBody Object body) {
        if (body instanceof List) {
            List<String> sns = (List<String>) body;
            return reportTaskService.submitGenerateZipTask(sns,null);
        }
        if (body instanceof Map) {
            Map<String, Object> m = (Map<String, Object>) body;
            Object snsObj = m.get("columnSns");
            String mode = m.get("mode") == null ? null : String.valueOf(m.get("mode"));
            if (!(snsObj instanceof List)) {
                throw new IllegalArgumentException("columnSns不能为空");
            }
            List<String> sns = (List<String>) snsObj;
            return reportTaskService.submitGenerateZipTask(sns, mode);
        }
        throw new IllegalArgumentException("不支持的请求体");
    }

    @PostMapping("/tasks/zip-existing")
    @Operation(summary = "提交批量打包已有报告ZIP任务（异步，不触发生成）")
    public Map<String, Object> submitZipExistingTask(@RequestBody List<String> sns) {
        return reportTaskService.submitZipExistingTask(sns);
    }

    @GetMapping("/tasks/{taskId}")
    @Operation(summary = "查询报告批量生成任务状态")
    public Map<String, Object> getReportTask(@PathVariable String taskId) {
        return reportTaskService.getTask(taskId).toResponse();
    }

    @GetMapping("/tasks/{taskId}/download")
    @Operation(summary = "下载报告批量生成任务ZIP")
    public ResponseEntity<FileSystemResource> downloadTaskZip(@PathVariable String taskId) {
        var zipFile = reportTaskService.getZipFileOrThrow(taskId);
        String filename = zipFile.getName();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/zip"))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + encodeFilename(filename) + "\"")
                .body(new FileSystemResource(zipFile));
    }

    @GetMapping("/statistics")
    @Operation(summary = "获取报告统计数据")
    public Map<String, Object> getReportStatistics() {
        return reportService.getColumnStatistics();
    }

    @GetMapping("/download/{columnSn}")
    @Operation(summary = "下载报告")
    public ResponseEntity<byte[]> downloadReport(@PathVariable String columnSn) throws IOException {
        byte[] reportBytes = reportService.downloadReport(columnSn);

        String fileName = buildReportFileName(columnSn);

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + encodeFilename(fileName) + "\"")
                .body(reportBytes);
    }

    @PostMapping("/download-zip")
    @Operation(summary = "按筛选条件打包下载报告ZIP")
    public ResponseEntity<StreamingResponseBody> downloadZipBySearchParams(@RequestBody Map<String, Object> searchParams) {
        String filename = "reports_" + DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss").format(LocalDateTime.now()) + ".zip";

        StreamingResponseBody body = outputStream -> reportService.writeReportsZipBySearchParams(searchParams, outputStream);

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/zip"))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + encodeFilename(filename) + "\"")
                .body(body);
    }

    @PostMapping("/search")
    @Operation(summary = "动态搜索报告")
    public Page<ReportView> searchReports(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestBody Map<String, Object> searchParams) {

        Page<Report> page = new Page<>(pageNum, pageSize);
        return reportService.searchReports(page, searchParams);
    }

    @GetMapping("/preview")
    @Operation(summary = "预览报告")
    public ResponseEntity<byte[]> previewReport(@RequestParam String columnSn) throws Exception {
        byte[] reportContent = reportService.previewReport(columnSn);

        String fileName = buildReportFileName(columnSn);

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + encodeFilename(fileName) + "\"")
                .body(reportContent);
    }

    /**
     * 请求参数类
     */
    @Setter
    @Getter
    public static class ReportRequest {
        private String columnSn;
        private String mode;
    }


    /**
     * 编码文件名，支持中文
     */
    private String encodeFilename(String filename) {
        try {
            return new String(filename.getBytes(StandardCharsets.UTF_8), StandardCharsets.ISO_8859_1);
        } catch (Exception e) {
            return filename;
        }
    }

}
