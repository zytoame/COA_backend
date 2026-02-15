package com.lifotronic.coa.service.report.impl;

import com.lifotronic.coa.annotation.LogRecord;
import com.lifotronic.coa.common.exception.BusinessException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lifotronic.coa.entity.Column.ChromatographyColumn;
import com.lifotronic.coa.service.Column.IChromatographyColumnService;
import com.lifotronic.coa.service.report.IReportService;
import com.lifotronic.coa.service.report.IReportTaskService;
import com.lifotronic.coa.utils.report.ReportZipUtils;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.zip.ZipOutputStream;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReportTaskService implements IReportTaskService {

    @Value("${file.storage.report-path}")
    private String reportBasePath;

    private final IReportService reportService;
    private final IChromatographyColumnService chromatographyColumnService;

    private final ConcurrentMap<String, ReportTaskInfo> tasks = new ConcurrentHashMap<>();

    // 仅生成报告（支持mode）
    @LogRecord(
            module = "report",
            type = "create",
            success = "成功提交批量生成报告任务（异步），数量: {{#p0.size()}}",
            fail = "提交批量生成报告任务（异步）失败，数量: {{#p0.size()}}",
            bizNo = "{{#p0.![#this]}}"
    )
    public Map<String, Object> submitGenerateOnlyTask(List<String> sns, String mode) {
        if (CollectionUtils.isEmpty(sns)) {
            throw new BusinessException("请选择要生成的报告");
        }

        // 生成任务ID
        String taskId = newTaskId();
        ReportTaskInfo info = new ReportTaskInfo();
        info.setTaskId(taskId);
        info.setType(TaskType.GENERATE_ONLY);
        info.setStatus(TaskStatus.PENDING);
        info.setTotal(sns.size());
        info.setDone(0);
        info.setSuccess(0);
        info.setFail(0);
        info.setFailed(new ConcurrentHashMap<>());
        info.setCreatedAt(LocalDateTime.now());
        info.setUpdatedAt(LocalDateTime.now());
        tasks.put(taskId, info);

        // 异步生成报告
        runGenerateOnly(taskId, sns, mode);

        Map<String, Object> result = new HashMap<>();
        result.put("taskId", taskId);
        return result;
    }

    /**
     * 异步生成报告
     */
    @Async("reportTaskExecutor")
    public void runGenerateOnly(String taskId, List<String> sns, String mode) {
        ReportTaskInfo task = tasks.get(taskId);
        if (task == null) return;

        long startNs = System.nanoTime();
        log.info("报告任务开始: taskId={}, type={}, total={}, mode={}", taskId, TaskType.GENERATE_ONLY, sns == null ? 0 : sns.size(), mode);

        // 更新任务状态为运行中
        task.setStatus(TaskStatus.RUNNING);
        task.setUpdatedAt(LocalDateTime.now());

        try {
            // 遍历层析柱SN
            if (sns != null) {
                for (String sn : sns) {
                    try {
                        // 生成报告
                        reportService.generateChromatographyReport(sn, mode);
                        task.setSuccess(task.getSuccess() + 1);
                    } catch (Exception e) {
                        task.setFail(task.getFail() + 1);
                        task.getFailed().put(sn, e.getMessage());
                        log.error("异步生成报告失败: taskId={}, sn={}", taskId, sn, e);
                    } finally {
                        task.setDone(task.getDone() + 1);
                        task.setUpdatedAt(LocalDateTime.now());
                    }
                }
            }

            // 只要有失败就标记FAILED，便于前端及时提示
            task.setStatus(task.getFail() > 0 ? TaskStatus.FAILED : TaskStatus.SUCCESS);
            task.setUpdatedAt(LocalDateTime.now());
            long costMs = (System.nanoTime() - startNs) / 1_000_000;
            log.info("报告任务结束: taskId={}, status={}, total={}, done={}, success={}, fail={}, costMs={}",
                    taskId, task.getStatus(), task.getTotal(), task.getDone(), task.getSuccess(), task.getFail(), costMs);
        } catch (Exception e) {
            task.setStatus(TaskStatus.FAILED);
            task.setUpdatedAt(LocalDateTime.now());
            log.error("异步生成报告任务异常: taskId={}", taskId, e);
            long costMs = (System.nanoTime() - startNs) / 1_000_000;
            log.info("报告任务结束: taskId={}, status={}, total={}, done={}, success={}, fail={}, costMs={}",
                    taskId, task.getStatus(), task.getTotal(), task.getDone(), task.getSuccess(), task.getFail(), costMs);
        }
    }

    // 仅打包已存在报告（不触发生成）
    @LogRecord(
            module = "report",
            type = "download",
            success = "成功提交批量打包现有报告ZIP任务（异步），数量: {{#p0.size()}}",
            fail = "提交批量打包现有报告ZIP任务（异步）失败，数量: {{#p0.size()}}",
            bizNo = "{{#p0.![#this]}}"
    )
    public Map<String, Object> submitZipExistingTask(List<String> sns) {
        if (CollectionUtils.isEmpty(sns)) {
            throw new BusinessException("请选择要下载的报告");
        }

        String taskId = newTaskId();
        ReportTaskInfo info = new ReportTaskInfo();
        info.setTaskId(taskId);
        info.setType(TaskType.ZIP_EXISTING);
        info.setStatus(TaskStatus.PENDING);
        info.setTotal(sns.size());
        info.setDone(0);
        info.setSuccess(0);
        info.setFail(0);
        info.setFailed(new ConcurrentHashMap<>());
        info.setCreatedAt(LocalDateTime.now());
        info.setUpdatedAt(LocalDateTime.now());
        tasks.put(taskId, info);

        runZipExisting(taskId, sns);

        Map<String, Object> result = new HashMap<>();
        result.put("taskId", taskId);
        return result;
    }

    /**
     * 异步打包已有报告
     */
    @Async("reportTaskExecutor")
    public void runZipExisting(String taskId, List<String> sns) {
        ReportTaskInfo task = tasks.get(taskId);
        if (task == null) return;

        long startNs = System.nanoTime();
        log.info("打包已有报告任务开始: taskId={}, type={}, total={}", taskId, TaskType.ZIP_EXISTING, sns == null ? 0 : sns.size());

        task.setStatus(TaskStatus.RUNNING);
        task.setUpdatedAt(LocalDateTime.now());

        String yearMonth = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM"));
        String zipDir = Paths.get(reportBasePath, yearMonth).toString();
        ensureDirExists(zipDir);

        String filename = "reports-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + "-" + taskId + ".zip";
        File zipFile = new File(zipDir, filename);

        try (FileOutputStream fos = new FileOutputStream(zipFile);
             ZipOutputStream zos = new ZipOutputStream(fos)) {

            Map<String, Integer> nameCount = new LinkedHashMap<>();

            if (sns != null) {
                for (String sn : sns) {
                    try {
                        // 读取已有报告文件
                        IReportService.ExistingReportFile f = reportService.readExistingReportFile(sn);
                        byte[] pdfBytes = f.getBytes();
                        String entryName = f.getFileName();

                        ReportZipUtils.putEntry(zos, entryName, nameCount, pdfBytes);
                        task.setSuccess(task.getSuccess() + 1);
                    } catch (Exception e) {
                        task.setFail(task.getFail() + 1);
                        task.getFailed().put(sn, e.getMessage());
                        log.error("异步打包已有报告失败: taskId={}, sn={}", taskId, sn, e);
                    } finally {
                        task.setDone(task.getDone() + 1);
                        task.setUpdatedAt(LocalDateTime.now());
                    }
                }
            }

            zos.finish();
            task.setZipPath(zipFile.getAbsolutePath());
            // 允许部分成功：只要成功打包过至少1个报告，就标记SUCCESS并允许下载；否则标记FAILED
            task.setStatus(task.getSuccess() > 0 ? TaskStatus.SUCCESS : TaskStatus.FAILED);
            task.setUpdatedAt(LocalDateTime.now());
            long costMs = (System.nanoTime() - startNs) / 1_000_000;
            log.info("报告任务结束: taskId={}, status={}, total={}, done={}, success={}, fail={}, zipPath={}, costMs={}",
                    taskId, task.getStatus(), task.getTotal(), task.getDone(), task.getSuccess(), task.getFail(), task.getZipPath(), costMs);
        } catch (Exception e) {
            task.setStatus(TaskStatus.FAILED);
            task.setUpdatedAt(LocalDateTime.now());
            log.error("异步打包已有报告ZIP任务失败: taskId={}", taskId, e);
            long costMs = (System.nanoTime() - startNs) / 1_000_000;
            log.info("报告任务结束: taskId={}, status={}, total={}, done={}, success={}, fail={}, costMs={}",
                    taskId, task.getStatus(), task.getTotal(), task.getDone(), task.getSuccess(), task.getFail(), costMs);
        }
    }

    // 生成并打包报告（支持mode）
    @LogRecord(
            module = "report",
            type = "create",
            success = "成功提交批量生成并打包ZIP任务（异步），数量: {{#p0.size()}}",
            fail = "提交批量生成并打包ZIP任务（异步）失败，数量: {{#p0.size()}}",
            bizNo = "{{#p0.![#this]}}"
    )
    public Map<String, Object> submitGenerateZipTask(List<String> sns, String mode) {
        if (CollectionUtils.isEmpty(sns)) {
            throw new BusinessException("请选择要生成的报告");
        }

        // 生成任务ID
        String taskId = newTaskId();
        ReportTaskInfo info = new ReportTaskInfo();
        info.setTaskId(taskId);
        info.setType(TaskType.GENERATE_ZIP);
        info.setStatus(TaskStatus.PENDING);
        info.setTotal(sns.size());
        info.setDone(0);
        info.setSuccess(0);
        info.setFail(0);
        info.setFailed(new ConcurrentHashMap<>());
        info.setCreatedAt(LocalDateTime.now());
        info.setUpdatedAt(LocalDateTime.now());
        tasks.put(taskId, info);

        // 异步生成并打包报告
        runGenerateZip(taskId, sns, mode);

        Map<String, Object> result = new HashMap<>();
        result.put("taskId", taskId);
        return result;
    }

    /**
     * 异步生成并打包报告
     */
    @Async("reportTaskExecutor")
    public void runGenerateZip(String taskId, List<String> sns, String mode) {
        ReportTaskInfo task = tasks.get(taskId);
        if (task == null) return;

        long startNs = System.nanoTime();
        log.info("生成并打包报告任务开始: taskId={}, type={}, total={}, mode={}", taskId, TaskType.GENERATE_ZIP, sns == null ? 0 : sns.size(), mode);

        // 更新任务状态为运行中
        task.setStatus(TaskStatus.RUNNING);
        task.setUpdatedAt(LocalDateTime.now());

        // 获取年月目录
        String yearMonth = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM"));
        String zipDir = Paths.get(reportBasePath, yearMonth).toString();
        ensureDirExists(zipDir);

        // 生成ZIP文件名
        String filename = "reports-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + "-" + taskId + ".zip";
        File zipFile = new File(zipDir, filename);

        // 创建ZIP文件
        try (FileOutputStream fos = new FileOutputStream(zipFile);
             ZipOutputStream zos = new ZipOutputStream(fos)) {

            Map<String, Integer> nameCount = new LinkedHashMap<>();

            if (sns != null) {
                for (String sn : sns) {
                    try {
                        // 生成PDF
                        byte[] pdfBytes;
                        pdfBytes = reportService.generateChromatographyReport(sn, mode);

                        ChromatographyColumn column = chromatographyColumnService.getOne(new LambdaQueryWrapper<ChromatographyColumn>()
                                .eq(ChromatographyColumn::getColumnSn, sn)
                                .or()
                                .eq(ChromatographyColumn::getProductSn, sn)
                                .last("limit 1"));

                        String entryName = (column != null && StringUtils.hasText(column.getProductSn()))
                                ? column.getProductSn() + ".pdf"
                                : String.format("%s.pdf", sn);

                        ReportZipUtils.putEntry(zos, entryName, nameCount, pdfBytes);
                        task.setSuccess(task.getSuccess() + 1);
                    } catch (Exception e) {
                        task.setFail(task.getFail() + 1);
                        task.getFailed().put(sn, e.getMessage());
                        log.error("异步生成并打包失败: taskId={}, sn={}", taskId, sn, e);
                    } finally {
                        task.setDone(task.getDone() + 1);
                        task.setUpdatedAt(LocalDateTime.now());
                    }
                }
            }

            zos.finish();
            task.setZipPath(zipFile.getAbsolutePath());
            task.setStatus(TaskStatus.SUCCESS);
            task.setUpdatedAt(LocalDateTime.now());
            long costMs = (System.nanoTime() - startNs) / 1_000_000;
            log.info("报告任务结束: taskId={}, status={}, total={}, done={}, success={}, fail={}, zipPath={}, costMs={}",
                    taskId, task.getStatus(), task.getTotal(), task.getDone(), task.getSuccess(), task.getFail(), task.getZipPath(), costMs);
        } catch (Exception e) {
            task.setStatus(TaskStatus.FAILED);
            task.setUpdatedAt(LocalDateTime.now());
            log.error("异步生成ZIP任务失败: taskId={}", taskId, e);
            long costMs = (System.nanoTime() - startNs) / 1_000_000;
            log.info("报告任务结束: taskId={}, status={}, total={}, done={}, success={}, fail={}, costMs={}",
                    taskId, task.getStatus(), task.getTotal(), task.getDone(), task.getSuccess(), task.getFail(), costMs);
        }
    }

    // 获取任务信息
    public ReportTaskInfo getTask(String taskId) {
        if (!StringUtils.hasText(taskId)) {
            throw new BusinessException("taskId不能为空");
        }
        ReportTaskInfo info = tasks.get(taskId);
        if (info == null) {
            throw new BusinessException("任务不存在: " + taskId);
        }
        return info;
    }

    // 获取ZIP文件
    @LogRecord(
            module = "report",
            type = "download",
            success = "成功下载报告批量生成任务ZIP，任务ID: {{#p0}}",
            fail = "下载报告批量生成任务ZIP失败，任务ID: {{#p0}}",
            bizNo = "{{#p0}}"
    )
    public File getZipFileOrThrow(String taskId) {
        ReportTaskInfo task = getTask(taskId);
        if (task.getType() != TaskType.GENERATE_ZIP && task.getType() != TaskType.ZIP_EXISTING) {
            throw new BusinessException("该任务不支持下载");
        }
        if (task.getStatus() != TaskStatus.SUCCESS) {
            throw new BusinessException("任务未完成，无法下载");
        }
        if (!StringUtils.hasText(task.getZipPath())) {
            throw new BusinessException("压缩包未生成");
        }
        File file = new File(task.getZipPath());
        if (!file.exists()) {
            throw new BusinessException("压缩包不存在");
        }
        return file;
    }

    // 生成任务ID
    private String newTaskId() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    // 确保目录存在
    private void ensureDirExists(String dir) {
        File file = new File(dir);
        if (!file.exists()) {
            boolean ok = file.mkdirs();
            if (!ok) {
                throw new BusinessException("创建任务目录失败: " + dir);
            }
        }
    }

    // 任务类型
    public enum TaskType {
        GENERATE_ONLY,
        GENERATE_ZIP,
        ZIP_EXISTING
    }

    // 任务状态
    public enum TaskStatus {
        PENDING,
        RUNNING,
        SUCCESS,
        FAILED
    }

    // 任务信息
    @Getter
    @Setter
    public static class ReportTaskInfo {
        private String taskId;
        private TaskType type;
        private TaskStatus status;
        private int total;
        private int done;
        private int success;
        private int fail;
        private Map<String, String> failed;
        private String zipPath;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;

        public Map<String, Object> toResponse() {
            Map<String, Object> result = new HashMap<>();
            result.put("taskId", taskId);
            result.put("type", type);
            result.put("status", status);
            result.put("total", total);
            result.put("done", done);
            result.put("success", success);
            result.put("fail", fail);
            result.put("failed", failed == null ? Collections.emptyMap() : failed);
            result.put("downloadReady", status == TaskStatus.SUCCESS && (type == TaskType.GENERATE_ZIP || type == TaskType.ZIP_EXISTING) && StringUtils.hasText(zipPath));
            result.put("createdAt", createdAt);
            result.put("updatedAt", updatedAt);
            return result;
        }
    }
}
