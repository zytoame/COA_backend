package com.lifotronic.coa.service.report.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lifotronic.coa.annotation.LogRecord;
import com.lifotronic.coa.common.exception.BusinessException;
import com.lifotronic.coa.domain.dto.response.ReportView;
import com.lifotronic.coa.entity.Column.ChromatographyColumn;
import com.lifotronic.coa.entity.Column.Report;
import com.lifotronic.coa.entity.Column.Standard;
import com.lifotronic.coa.entity.Column.SnMapping;
import com.lifotronic.coa.entity.SignatureSettings;
import com.lifotronic.coa.integration.sap.zsd071.Zsd071Client;
import com.lifotronic.coa.mapper.report.ReportMapper;
import com.lifotronic.coa.mapper.Column.SnMappingMapper;
import com.lifotronic.coa.service.Column.IChromatographyColumnService;
import com.lifotronic.coa.service.report.IReportService;
import com.lifotronic.coa.service.report.IStandardService;
import com.lifotronic.coa.service.signature.ISignatureSettingsService;
import com.lifotronic.coa.utils.report.AsposeConverter;
import com.lifotronic.coa.utils.report.ReportRenderer;

import com.lifotronic.coa.utils.report.ReportZipUtils;
import jakarta.annotation.PostConstruct;
import lombok.Data;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.xwpf.usermodel.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.io.BufferedInputStream;
import java.io.OutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.StandardCopyOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.zip.ZipOutputStream;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReportServiceImpl extends ServiceImpl<ReportMapper, Report> implements IReportService {
    private final ResourceLoader resourceLoader;
    private final IStandardService standardService;
    private final IChromatographyColumnService chromatographyColumnService;
    private final ISignatureSettingsService signatureSettingsService;
    private final Zsd071Client zsd071Client;
    private final SnMappingMapper snMappingMapper;
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final String CURRENT_VERSION = "CURRENT";
    private static final String BACKUP_VERSION_PREFIX = "BACKUP_";
    private final ReportMapper reportMapper;
    private final ReportRenderer renderer;

    @Value("${file.storage.report-path}")
    private String reportBasePath;

    @Value("${file.storage.signature-path}")
    private String signatureBasePath;

    @Value("${report.warmup.enabled:true}")
    private boolean reportWarmupEnabled;

    private static final long SIGNATURE_CACHE_TTL_MS = 60_000;
    private volatile SignatureSettings signatureSettingsCache;
    private volatile long signatureSettingsCacheAtMs;
    private final ConcurrentMap<String, byte[]> signaturePngBytesCache = new ConcurrentHashMap<>();

    private final ConcurrentMap<String, ReentrantLock> columnReportLocks = new ConcurrentHashMap<>();

    /**
     * 使用报告锁
     */
    private <T> T withColumnReportLock(String columnSn, Callable<T> action) throws Exception {
        ReentrantLock lock = columnReportLocks.computeIfAbsent(columnSn, k -> new ReentrantLock());
        lock.lock();
        try {
            return action.call();
        } finally {
            try {
                lock.unlock();
            } finally {
                if (!lock.hasQueuedThreads() && !lock.isLocked()) {
                    columnReportLocks.remove(columnSn, lock);
                }
            }
        }
    }

    // 定义模板类型
    @Getter
    public enum TemplateType {
        CHINESE("ChineseTemplate.docx"),
        ENGLISH("EnglishTemplate.docx");

        private final String templateName;
        private static final String TEMPLATE_PATH_PREFIX = "classpath:templates/";

        TemplateType(String templateName) {
            this.templateName = templateName;
        }

        public String getTemplatePath() {
            return TEMPLATE_PATH_PREFIX + templateName;
        }
    }

    /**
     * 报告引擎预热
     */
    @PostConstruct
    private void warmUpReportEngines() {
        if (!reportWarmupEnabled) {
            log.info("报告引擎预热已关闭: report.warmup.enabled=false");
            return;
        }
        long startNs = System.nanoTime();
        try {
            SignatureSettings settings = null;
            try {
                settings = getSignatureSettingsCached();
            } catch (Exception e) {
                log.warn("预热失败: 读取签名配置异常: {}", e.getMessage());
            }

            for (TemplateType templateType : TemplateType.values()) {
                Path tmpTemplate = null;
                Path tmpDocx = null;
                try {
                    // 加载模板资源
                    var resource = resourceLoader.getResource(templateType.getTemplatePath());
                    if (!resource.exists()) {
                        continue;
                    }

                    // 复制模板到临时文件
                    tmpTemplate = Files.createTempFile("coa-warmup-template-", ".docx");
                    try (InputStream templateStream = resource.getInputStream()) {
                        Files.copy(templateStream, tmpTemplate, StandardCopyOption.REPLACE_EXISTING);
                    }

                    // 读取DOCX
                    try (InputStream is = Files.newInputStream(tmpTemplate);
                         XWPFDocument document = new XWPFDocument(is)) {
                        tmpDocx = Files.createTempFile("coa-warmup-docx-", ".docx");
                        try (OutputStream os = Files.newOutputStream(tmpDocx)) {
                            // 直接写回，确保能正常读写
                            document.write(os);
                        }
                    }

                    // 转PDF
                    AsposeConverter.wordToPdf(tmpDocx);

                    // 预热签名PNG
                    if (settings != null) {
                        boolean isEnglish = templateType == TemplateType.ENGLISH;
                        String inspectionKey = isEnglish ? settings.getInspectionSignatureKeyEn() : settings.getInspectionSignatureKey();
                        String auditKey = isEnglish ? settings.getAuditSignatureKeyEn() : settings.getAuditSignatureKey();

                        // 预热PNG字节数组缓存
                        if (StringUtils.hasText(inspectionKey)) {
                            Path inspectionPng = Paths.get(signatureBasePath, inspectionKey);
                            try {
                                getPngBytesCached(inspectionPng);
                            } catch (Exception e) {
                                log.warn("预热失败: 读取检验员签名PNG异常: path={}, err={}", inspectionPng, e.getMessage());
                            }
                        }
                        if (StringUtils.hasText(auditKey)) {
                            Path auditPng = Paths.get(signatureBasePath, auditKey);
                            try {
                                getPngBytesCached(auditPng);
                            } catch (Exception e) {
                                log.warn("预热失败: 读取审核员签名PNG异常: path={}, err={}", auditPng, e.getMessage());
                            }
                        }
                    }
                } catch (Exception e) {
                    log.warn("报告引擎预热失败: templateType={}, err={}", templateType, e.getMessage());
                } finally {
                    // 清理临时文件
                    if (tmpDocx != null) {
                        try {
                            Files.deleteIfExists(tmpDocx);
                        } catch (Exception ignore) {
                        }
                    }
                    if (tmpTemplate != null) {
                        try {
                            Files.deleteIfExists(tmpTemplate);
                        } catch (Exception ignore) {
                        }
                    }
                }
            }
        } finally {
            long costMs = (System.nanoTime() - startNs) / 1_000_000;
            log.info("报告引擎预热完成: costMs={}", costMs);
        }
    }

    // 获取缓存的签名设置
    private SignatureSettings getSignatureSettingsCached() {
        long now = System.currentTimeMillis();
        SignatureSettings cached = signatureSettingsCache;
        if (cached != null && (now - signatureSettingsCacheAtMs) <= SIGNATURE_CACHE_TTL_MS) {
            return cached;
        }
        SignatureSettings fresh = signatureSettingsService.getSettings();
        signatureSettingsCache = fresh;
        signatureSettingsCacheAtMs = now;
        return fresh;
    }

    // 缓存签名PNG字节数组
    private void getPngBytesCached(Path pngPath) throws IOException {
        String key = pngPath.toAbsolutePath().toString();
        byte[] cached = signaturePngBytesCache.get(key);
        if (cached != null) {
            return;
        }
        byte[] bytes = Files.readAllBytes(pngPath);
        signaturePngBytesCache.put(key, bytes);
    }

    // 获取当前内存使用量
    private static long usedMemoryBytes() {
        Runtime rt = Runtime.getRuntime();
        return rt.totalMemory() - rt.freeMemory();
    }

    // 字节转换为MB
    private static long bytesToMb(long bytes) {
        return bytes <= 0 ? 0 : bytes / 1024 / 1024;
    }

    @LogRecord(
            module = "report",
            type = "delete",
            success = "删除报告成功，reportId: {{#p0}}",
            fail = "删除报告失败，reportId: {{#p0}}，error: {{#errorMsg}}",
            bizNo = "{{#p0}}"
    )
    @Override
    public void deleteReport(Long reportId) {
        if (reportId == null) {
            throw new BusinessException("reportId不能为空");
        }

        Report report = reportMapper.selectById(reportId);
        if (report == null) {
            throw new BusinessException("报告不存在");
        }

        // 1) 尝试删除文件（失败不阻断）
        try {
            if (StringUtils.hasText(report.getStoragePath())) {
                Files.deleteIfExists(Paths.get(report.getStoragePath()));
            }
        } catch (Exception e) {
            log.warn("删除报告文件失败: reportId={}, path={}, err={}", reportId, report.getStoragePath(), e.getMessage());
        }

        // 2) 删除数据库记录
        reportMapper.deleteById(reportId);

        // 3) 若删除的是CURRENT版本，且该柱子已没有CURRENT报告，则回退柱子状态，避免显示已生成但实际不存在
        if (StringUtils.hasText(report.getColumnSn()) && CURRENT_VERSION.equalsIgnoreCase(report.getVersion())) {
            Long remain = reportMapper.selectCount(new LambdaQueryWrapper<Report>()
                    .eq(Report::getColumnSn, report.getColumnSn())
                    .eq(Report::getVersion, CURRENT_VERSION));
            if (remain == null || remain <= 0) {
                ChromatographyColumn column = chromatographyColumnService.getChromatographyColumn(report.getColumnSn());
                if (column != null && "已生成报告".equals(column.getStatus())) {
                    column.setStatus("已审核");
                    chromatographyColumnService.updateById(column);
                }
            }
        }
    }

    /**
     * 根据层析柱序列号生成报告（支持模式：备份后覆盖/仅覆盖/清空历史后覆盖）
     */
    @LogRecord(
            module = "report",
            type = "create",
            success = "成功生成并保存层析柱报告，序列号: {{#p0}}",
            fail = "生成{{#p0}}层析柱报告失败，{{#errorMsg}} ",
            bizNo = "{{#p0}}"
    )
    @Override
    public byte[] generateChromatographyReport(String sn, String mode) throws Exception {
        long startNs = System.nanoTime();
        String resolvedColumnSn = resolveColumnSn(sn);

        // 解析生成模式，默认为仅覆盖
        String safeMode = StringUtils.hasText(mode) ? mode.trim() : GenerateMode.OVERWRITE_ONLY.name();
        GenerateMode generateMode;
        try {
            generateMode = GenerateMode.valueOf(safeMode);
        } catch (Exception e) {
            throw new BusinessException("不支持的生成模式: " + safeMode);
        }

        log.info("生成报告开始: columnSn={}, mode={}", resolvedColumnSn, generateMode);

        // 第一阶段：锁外生成 PDF（耗时大），减少锁持有时间，提高并发响应速度
        ChromatographyColumn columnSnapshot = chromatographyColumnService.getChromatographyColumn(resolvedColumnSn);
        if (columnSnapshot == null) {
            throw new BusinessException("层析柱信息不存在");
        }

        TemplateType templateTypeSnapshot = null;
        byte[] pdfBytesSnapshot = null;

        String snapshotStatus = columnSnapshot.getStatus();
        if (!"已审核".equals(snapshotStatus) && !"合格".equals(snapshotStatus) && !"已生成报告".equals(snapshotStatus)) {
            throw new BusinessException("层析柱状态为" + snapshotStatus + "，无法生成报告");
        }
        Standard standardSnapshot = standardService.getColumnStandard(resolvedColumnSn);
        if (standardSnapshot == null) {
            throw new BusinessException("未找到对应的标准数据");
        }
        templateTypeSnapshot = determineTemplateType(standardSnapshot);
        pdfBytesSnapshot = doGeneratePdfBytes(columnSnapshot, resolvedColumnSn, templateTypeSnapshot, standardSnapshot);

        // 第二阶段：锁内落盘/备份/写库（临界区尽量短）
        final TemplateType templateTypeOutside = templateTypeSnapshot;
        final byte[] pdfBytesOutside = pdfBytesSnapshot;
        return withColumnReportLock(resolvedColumnSn, () -> {
            try {
                ChromatographyColumn column = chromatographyColumnService.getChromatographyColumn(resolvedColumnSn);
                if (column == null) {
                    throw new BusinessException("层析柱信息不存在");
                }

                String status = column.getStatus();

                if (!"已审核".equals(status) && !"合格".equals(status) && !"已生成报告".equals(status)) {
                    throw new BusinessException("层析柱状态为" + status + "，无法生成报告");
                }

                byte[] pdfBytes = pdfBytesOutside;
                TemplateType templateType = templateTypeOutside;

                // 保险：若锁外没生成成功，则锁内补一次生成
                if (pdfBytes == null || templateType == null) {
                    Standard standard = standardService.getColumnStandard(resolvedColumnSn);
                    if (standard == null) {
                        throw new BusinessException("未找到对应的标准数据");
                    }
                    templateType = determineTemplateType(standard);
                    pdfBytes = doGeneratePdfBytes(column, resolvedColumnSn, templateType, standard);
                }

                Report current = getCurrentReportOrLatest(resolvedColumnSn);
                if (current == null) {
                    createCurrentReport(resolvedColumnSn, templateType, pdfBytes);
                } else {
                    if (generateMode == GenerateMode.PURGE_AND_OVERWRITE) {
                        purgeBackupReports(resolvedColumnSn);
                    }
                    if (generateMode == GenerateMode.BACKUP_OVERWRITE) {
                        backupCurrentReportFileAndInsertRecord(current);
                    }
                    overwriteCurrentReport(current, templateType, pdfBytes);
                }

                column.setStatus("已生成报告");
                column.setId(column.getId());
                chromatographyColumnService.updateById(column);

                long costMs = (System.nanoTime() - startNs) / 1_000_000;
                log.info("生成报告成功: columnSn={}, mode={}, pdfBytesLen={}, costMs={}", resolvedColumnSn, generateMode, pdfBytes.length, costMs);
                return pdfBytes;
            } catch (BusinessException e) {
                long costMs = (System.nanoTime() - startNs) / 1_000_000;
                log.warn("生成报告失败(业务异常): columnSn={}, mode={}, costMs={}, msg={}", resolvedColumnSn, generateMode, costMs, e.getMessage());
                throw e;
            } catch (Exception e) {
                long costMs = (System.nanoTime() - startNs) / 1_000_000;
                log.error("生成报告失败(系统异常): columnSn={}, mode={}, costMs={}", resolvedColumnSn, generateMode, costMs, e);
                throw e;
            }
        });
    }

    /**
     * 获取层析柱数量
     */
    @Override
    public Map<String, Object> getColumnStatistics() {
        Map<String, Object> statistics = new HashMap<>();

        // 层析柱总数（用于首页展示：层析柱总数）
        long totalCount = chromatographyColumnService.count();
        statistics.put("totalReports", totalCount);

        // 已完成审核数量（状态为"已审核"）
        long approvedCount = chromatographyColumnService.count(
                new LambdaQueryWrapper<ChromatographyColumn>()
                        .eq(ChromatographyColumn::getStatus, "已审核")
        );
        statistics.put("approvedReports", approvedCount);

        // 待处理数量（状态为"合格"需要审核的）
        long pendingCount = chromatographyColumnService.count(
                new LambdaQueryWrapper<ChromatographyColumn>()
                        .eq(ChromatographyColumn::getStatus, "合格")
        );
        statistics.put("pendingReports", pendingCount);

        // 不合格数量
        long unqualifiedCount = chromatographyColumnService.count(
                new LambdaQueryWrapper<ChromatographyColumn>()
                        .eq(ChromatographyColumn::getStatus, "不合格")
        );
        statistics.put("unqualifiedReports", unqualifiedCount);

        // 报告数量
        long generatedCount = chromatographyColumnService.count(
                new LambdaQueryWrapper<ChromatographyColumn>()
                        .eq(ChromatographyColumn::getStatus, "已生成报告")
        );
        statistics.put("generatedReports", generatedCount);

        return statistics;
    }

    /**
     * 获取当前报告，若无则返回最新报告
     */
    private Report getCurrentReportOrLatest(String columnSn) {
        Report current = reportMapper.selectOne(new LambdaQueryWrapper<Report>()
                .eq(Report::getColumnSn, columnSn)
                .eq(Report::getVersion, CURRENT_VERSION)
                .orderByDesc(Report::getGeneratedAt)
                .last("LIMIT 1"));
        if (current != null) return current;
        return getOne(new LambdaQueryWrapper<Report>()
                .eq(Report::getColumnSn, columnSn)
                .orderByDesc(Report::getGeneratedAt)
                .last("LIMIT 1"));
    }

    /**
     * 从模板生成PDF字节数组
     */
    private byte[] doGeneratePdfBytes(ChromatographyColumn column, String columnSn, TemplateType templateType, Standard standard) throws Exception {
        // 记录开始时间
        long startNs = System.nanoTime();
        // 记录内存使用情况
        long memStart = usedMemoryBytes();
        log.info("报告生成阶段: start, columnSn={}, templateType={}, usedMemMB={}", columnSn, templateType, bytesToMb(memStart));

        // 加载模板资源
        var resource = resourceLoader.getResource(templateType.getTemplatePath());
        List<Path> tmpFiles = new ArrayList<>();
        Path tmpTemplate = Files.createTempFile("coa-template-", ".docx");
        tmpFiles.add(tmpTemplate);
        boolean deleteTmpTemplate = true;
        try {
            if (!resource.exists()) {
                throw new BusinessException("未找到报告模板文件: " + templateType.getTemplatePath());
            }
            // 复制模板到临时文件
            long bytesCopied;
            // 记录复制开始时间
            long copyStartNs = System.nanoTime();
            try (InputStream templateStream = resource.getInputStream()) {
                bytesCopied = Files.copy(templateStream, tmpTemplate, StandardCopyOption.REPLACE_EXISTING);
            }
            // 获取临时文件大小
            long tmpSize = 0L;
            try {
                tmpSize = Files.size(tmpTemplate);
            } catch (Exception ignore) {
            }
            // 计算复制耗时
            long copyCostMs = (System.nanoTime() - copyStartNs) / 1_000_000;
            log.info("报告生成阶段: template_copied, columnSn={}, costMs={}, bytesCopied={}, fileSize={}, usedMemMB={}",
                    columnSn, copyCostMs, bytesCopied, tmpSize, bytesToMb(usedMemoryBytes()));

            // 构建占位符映射
            Map<String, String> placeholders = buildPlaceholderMap(column, columnSn, templateType, standard);
            // 生成PDF字节数组
            byte[] pdfBytes = renderer.generatePdfBytesFromTemplateDocx(tmpTemplate, columnSn, templateType, placeholders);
            long costMs = (System.nanoTime() - startNs) / 1_000_000;
            long memEnd = usedMemoryBytes();
            log.info("报告生成阶段: end, columnSn={}, templateType={}, totalCostMs={}, pdfBytesLen={}, usedMemMB={}, deltaMemMB={}",
                    columnSn, templateType, costMs, pdfBytes.length, bytesToMb(memEnd), bytesToMb(memEnd - memStart));

            return pdfBytes;
        } catch (Exception e) {
            deleteTmpTemplate = false;
            long tmpSize = 0L;
            try {
                tmpSize = Files.size(tmpTemplate);
            } catch (Exception ignore) {
            }
            log.error("生成报告失败，已保留临时模板文件用于排查: {}, fileSize={} bytes, templatePath={}",
                    tmpTemplate, tmpSize, templateType.getTemplatePath(), e);
            throw e;
        } finally {
            // 清理临时文件
            if (deleteTmpTemplate) {
                for (Path p : tmpFiles) {
                    try {
                        Files.deleteIfExists(p);
                    } catch (Exception ignore) {
                    }
                }
            }
        }
    }

    /**
     * 创建当前报告文件和记录
     */
    private void createCurrentReport(String columnSn, TemplateType templateType, byte[] pdfBytes) throws IOException {
        ChromatographyColumn column = chromatographyColumnService.getChromatographyColumn(columnSn);
        if (column == null) {
            throw new BusinessException("层析柱信息不存在");
        }
        if (!StringUtils.hasText(column.getProductSn())) {
            throw new BusinessException("未维护成品序列号，无法生成报告");
        }
        String yearMonth = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM"));
        // 以成品序列号作为文件名
        String fileName = column.getProductSn() + ".pdf";
        // 构建存储路径
        String storagePath = Paths.get(reportBasePath, yearMonth).toString();
        // 构建完整文件路径
        String fullFilePath = Paths.get(storagePath, fileName).toString();
        // 创建目录
        Files.createDirectories(Paths.get(storagePath));
        try {
            // 写入文件
            Files.write(Paths.get(fullFilePath), pdfBytes);
        } catch (Exception e) {
            log.error("PDF报告写入失败: columnSn={}, productSn={}, path={}, bytesLen={}",
                    columnSn, column.getProductSn(), fullFilePath, pdfBytes == null ? 0 : pdfBytes.length, e);
            throw e;
        }

        // 创建报告记录
        Report report = new Report();
        report.setColumnSn(columnSn);
        report.setProductSn(column.getProductSn());
        report.setReportType(templateType == TemplateType.CHINESE ? Report.ReportType.CN : Report.ReportType.EN);
        report.setFileSize((long) pdfBytes.length);
        report.setGeneratedAt(LocalDateTime.now());
        report.setDownloadCount(0);
        report.setStatus(Report.Status.GENERATED);
        report.setVersion(CURRENT_VERSION);
        report.setStoragePath(fullFilePath);
        report.setReportName(columnSn);
        report.setFileName(fileName);
        report.setFileMd5(calculateMD5(pdfBytes));
        reportMapper.insert(report);
        log.debug("PDF报告保存成功: columnSn={}, productSn={}, path={}", columnSn, column.getProductSn(), fullFilePath);
    }

    /**
     * 覆盖当前报告文件和记录
     */
    private void overwriteCurrentReport(Report current, TemplateType templateType, byte[] pdfBytes) throws IOException {
        // 路径为空的 抛出异常
        if (!StringUtils.hasText(current.getStoragePath())) {
            throw new BusinessException("当前报告存储路径为空，无法覆盖");
        }

        ChromatographyColumn column = chromatographyColumnService.getChromatographyColumn(current.getColumnSn());
        if (column == null) {
            throw new BusinessException("层析柱信息不存在");
        }
        if (!StringUtils.hasText(column.getProductSn())) {
            throw new BusinessException("未维护成品序列号，无法生成报告");
        }

        // 以成品序列号作为文件名
        String desiredFileName = column.getProductSn() + ".pdf";
        // 目标路径
        String targetPath = current.getStoragePath();
        // 当前报告文件无文件名或文件名不匹配时，需要重新生成文件名
        if (!StringUtils.hasText(current.getFileName()) || !desiredFileName.equalsIgnoreCase(current.getFileName())) {
            String yearMonth = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM"));
            String storagePath = Paths.get(reportBasePath, yearMonth).toString();
            // 创建目录
            Files.createDirectories(Paths.get(storagePath));
            targetPath = Paths.get(storagePath, desiredFileName).toString();
        } else {
            // 创建目录
            Files.createDirectories(Paths.get(targetPath).getParent());
        }

        // 写入文件
        try {
            Files.write(Paths.get(targetPath), pdfBytes);
        } catch (Exception e) {
            log.error("PDF报告覆盖写入失败: reportId={}, columnSn={}, path={}, bytesLen={}",
                    current.getId(), current.getColumnSn(), targetPath, pdfBytes == null ? 0 : pdfBytes.length, e);
            throw e;
        }

        // 更新报告记录
        Report update = new Report();
        update.setId(current.getId());
        update.setProductSn(column.getProductSn());
        update.setReportType(templateType == TemplateType.CHINESE ? Report.ReportType.CN : Report.ReportType.EN);
        update.setFileSize((long) pdfBytes.length);
        update.setGeneratedAt(LocalDateTime.now());
        update.setStatus(Report.Status.GENERATED);
        update.setVersion(CURRENT_VERSION);
        update.setFileMd5(calculateMD5(pdfBytes));
        update.setStoragePath(targetPath);
        update.setFileName(desiredFileName);
        updateById(update);
    }

    /**
     * 备份当前报告文件并插入备份记录
     */
    private void backupCurrentReportFileAndInsertRecord(Report current) throws IOException {
        if (!StringUtils.hasText(current.getStoragePath())) {
            return;
        }
        Path currentPath = Paths.get(current.getStoragePath());
        if (!Files.exists(currentPath)) {
            return;
        }

        // 备份文件名
        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        Path backupDir = Paths.get(reportBasePath, "backup");
        Files.createDirectories(backupDir);

        String snForFile = StringUtils.hasText(current.getProductSn()) ? current.getProductSn() : current.getColumnSn();
        String backupFileName = snForFile + "_" + timestamp + ".pdf";
        Path backupPath = backupDir.resolve(backupFileName);
        Files.copy(currentPath, backupPath, StandardCopyOption.REPLACE_EXISTING);

        // 创建备份记录
        Report backup = new Report();
        backup.setColumnSn(current.getColumnSn());
        backup.setProductSn(current.getProductSn());
        backup.setReportType(current.getReportType());
        backup.setFileSize(Files.size(backupPath));
        backup.setGeneratedAt(current.getGeneratedAt());
        backup.setDownloadCount(0);
        backup.setStatus(Report.Status.GENERATED);
        backup.setVersion(BACKUP_VERSION_PREFIX + timestamp);
        backup.setStoragePath(backupPath.toString());
        backup.setReportName(current.getReportName());
        backup.setFileName(backupFileName);
        backup.setFileMd5(current.getFileMd5());
        reportMapper.insert(backup);
    }

    /**
     * 清理历史备份报告
     */
    private void purgeBackupReports(String columnSn) {
        List<Report> backups = reportMapper.selectList(new LambdaQueryWrapper<Report>()
                .eq(Report::getColumnSn, columnSn)
                .likeRight(Report::getVersion, BACKUP_VERSION_PREFIX));
        if (CollectionUtils.isEmpty(backups)) return;

        for (Report report : backups) {
            try {
                if (StringUtils.hasText(report.getStoragePath())) {
                    Files.deleteIfExists(Paths.get(report.getStoragePath()));
                }
            } catch (Exception e) {
                log.warn("删除历史报告文件失败: reportId={}, path={}", report.getId(), report.getStoragePath(), e);
            }
        }

        reportMapper.delete(new LambdaQueryWrapper<Report>()
                .eq(Report::getColumnSn, columnSn)
                .likeRight(Report::getVersion, BACKUP_VERSION_PREFIX));
    }

    public enum GenerateMode {
        BACKUP_OVERWRITE,
        OVERWRITE_ONLY,
        PURGE_AND_OVERWRITE
    }

    //计算文件MD5
    private String calculateMD5(byte[] bytes) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(bytes);
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            log.error("计算MD5失败", e);
            return null;
        }
    }

    /**
     * 下载报告
     */
    @LogRecord(
            module = "report",
            type = "download",
            success = "下载层析柱{{#p0}}的报告",
            fail = "下载层析柱{{#p0}}的报告失败:{{#errorMsg}}",
            bizNo = "{{#p0}}"
    )
    @Override
    public byte[] downloadReport(String sn) throws IOException {
        long startNs = System.nanoTime();
        String resolvedColumnSn = resolveColumnSn(sn);
        try {
            // 获取报告记录
            Report report = getCurrentReportOrLatest(resolvedColumnSn);
            if (report == null) {
                throw new BusinessException("报告不存在");
            }
            Report updateEntity = new Report();
            updateEntity.setId(report.getId());
            updateEntity.setDownloadCount(report.getDownloadCount() + 1);
            updateById(updateEntity);

            // 从文件系统读取
            return readReportBytes(report);
        } catch (BusinessException e) {
            long costMs = (System.nanoTime() - startNs) / 1_000_000;
            log.warn("下载报告失败(业务异常): sn={}, resolvedColumnSn={}, costMs={}, msg={}", sn, resolvedColumnSn, costMs, e.getMessage());
            throw e;
        } catch (IOException e) {
            long costMs = (System.nanoTime() - startNs) / 1_000_000;
            log.error("下载报告失败(IO异常): sn={}, resolvedColumnSn={}, costMs={}", sn, resolvedColumnSn, costMs, e);
            throw e;
        } catch (Exception e) {
            long costMs = (System.nanoTime() - startNs) / 1_000_000;
            log.error("下载报告失败(系统异常): sn={}, resolvedColumnSn={}, costMs={}", sn, resolvedColumnSn, costMs, e);
            throw e;
        }
    }

    /**
     * 动态查询报告
     */
    @Override
    public Page<ReportView> searchReports(Page<Report> page, Map<String, Object> searchParams) {
        ReportQueryBuildResult buildResult = buildReportQueryWrapper(searchParams);
        if (buildResult.empty) {
            ReportViewPage emptyPage = new ReportViewPage(page.getCurrent(), page.getSize(), 0);
            emptyPage.setRecords(new ArrayList<>());
            emptyPage.setSapWarning(buildResult.sapWarning);
            return emptyPage;
        }
        LambdaQueryWrapper<Report> queryWrapper = buildResult.wrapper;

        // 执行分页查询
        Page<Report> reportPage = page(page, queryWrapper);
        List<Report> reportRecords = reportPage.getRecords();

        if (CollectionUtils.isEmpty(reportRecords)) {
            ReportViewPage emptyPage = new ReportViewPage(reportPage.getCurrent(), reportPage.getSize(), reportPage.getTotal());
            emptyPage.setRecords(new ArrayList<>());
            emptyPage.setSapWarning(buildResult.sapWarning);
            return emptyPage;
        }

        // 查询层析柱信息
        List<String> columnSnList = reportRecords.stream()
                .map(Report::getColumnSn)
                .filter(StringUtils::hasText)
                .distinct()
                .collect(Collectors.toList());

        List<ChromatographyColumn> columns = chromatographyColumnService.list(
                new LambdaQueryWrapper<ChromatographyColumn>().in(ChromatographyColumn::getColumnSn, columnSnList)
        );
        Map<String, ChromatographyColumn> columnMap = columns.stream()
                .collect(Collectors.toMap(ChromatographyColumn::getColumnSn, c -> c, (a, b) -> a));

        // 构建视图对象列表
        List<ReportView> views = new ArrayList<>();
        for (Report report : reportRecords) {
            ReportView view = new ReportView();
            view.setId(report.getId());
            view.setColumnSn(report.getColumnSn());
            view.setProductSn(report.getProductSn());
            view.setReportName(report.getReportName());
            view.setReportType(report.getReportType());
            view.setFileName(report.getFileName());
            view.setFileSize(report.getFileSize());
            view.setGeneratedAt(report.getGeneratedAt());
            view.setDownloadCount(report.getDownloadCount());
            view.setStatus(report.getStatus());
            
            ChromatographyColumn column = columnMap.get(report.getColumnSn());
            if (column != null) {
                view.setAufnr(column.getAufnr());
                view.setMode(column.getMode());
                view.setInspectionDate(column.getInspectionDate());
                view.setColumnStatus(column.getStatus());
            }
            views.add(view);
        }

        ReportViewPage resultPage = new ReportViewPage(reportPage.getCurrent(), reportPage.getSize(), reportPage.getTotal());
        resultPage.setRecords(views);
        resultPage.setPages(reportPage.getPages());
        // SAP 查询失败时，会降级为本地查询；这里把告警信息透出给前端提示用户
        resultPage.setSapWarning(buildResult.sapWarning);
        return resultPage;
    }

    @Data
    private static class ReportViewPage extends Page<ReportView> {
        /**
         * SAP 查询失败但已降级为本地查询时的提示信息（为空表示未发生降级）
         */
        private String sapWarning;

        private ReportViewPage(long current, long size, long total) {
            super(current, size, total);
        }
    }

    private static class ReportQueryBuildResult {
        private final LambdaQueryWrapper<Report> wrapper;
        private final boolean empty;
        private final String sapWarning;

        private ReportQueryBuildResult(LambdaQueryWrapper<Report> wrapper, boolean empty, String sapWarning) {
            this.wrapper = wrapper;
            this.empty = empty;
            this.sapWarning = sapWarning;
        }
    }

    // 构建报告查询条件结果
    private ReportQueryBuildResult buildReportQueryWrapper(Map<String, Object> searchParams) {
        LambdaQueryWrapper<Report> queryWrapper = new LambdaQueryWrapper<>();

        // SAP 查询失败时的降级提示（透出给前端）
        String sapWarning = null;

        List<String> matchedColumnSns = null;
        if (searchParams != null && !searchParams.isEmpty()) {
            // sap查询
            List<String> sapMatchedColumnSns = null;
            if (hasSapRfcParams(searchParams)) {
                log.info(
                        "【报告查询】触发SAP过滤: GI_VBELN={}, GI_AUFNR={}, GI_RSNUM={}, GI_ZDH={}, GI_ZBHLS={}",
                        searchParams.get("GI_VBELN"),
                        searchParams.get("GI_AUFNR"),
                        searchParams.get("GI_RSNUM"),
                        searchParams.get("GI_ZDH"),
                        searchParams.get("GI_ZBHLS")
                );
                try {
                    sapMatchedColumnSns = querySapMatchedColumnSns(searchParams);
                    log.info("【报告查询】SAP 返回匹配 columnSn 数量: {}", sapMatchedColumnSns == null ? 0 : sapMatchedColumnSns.size());
                    if (CollectionUtils.isEmpty(sapMatchedColumnSns)) {
                        log.info("【报告查询】SAP 匹配结果为空，本次报告查询直接返回空结果（非GI_AUFNR场景会以业务异常阻止）");
                        return new ReportQueryBuildResult(queryWrapper, true, null);
                    }
                } catch (BusinessException e) {
                    if (hasParam(searchParams, "GI_AUFNR")) {
                        log.warn("SAP 按工单号(GI_AUFNR)查询失败，已降级为按工单号本地查询: {}", e.getMessage());
                        sapWarning = "SAP 按工单号查询失败，已降级为按工单号本地查询：" + e.getMessage();
                    } else {
                        // 非工单号场景：必须依赖 SAP 过滤，禁止降级为本地查询
                        log.warn("【报告查询】SAP 查询失败(非GI_AUFNR不允许降级): {}", e.getMessage());
                        throw e;
                    }
                    sapMatchedColumnSns = null;
                } catch (Exception e) {
                    if (hasParam(searchParams, "GI_AUFNR")) {
                        log.warn("SAP 按工单号(GI_AUFNR)查询异常，已降级为按工单号本地查询: {}", e.getMessage());
                        sapWarning = "SAP 按工单号查询异常，已降级为按工单号本地查询：" + e.getMessage();
                    } else {
                        // 非工单号场景：必须依赖 SAP 过滤，禁止降级为本地查询
                        log.warn("【报告查询】SAP 查询异常(非GI_AUFNR不允许降级): {}", e.getMessage());
                        throw new BusinessException("SAP 查询异常: " + e.getMessage());
                    }
                    sapMatchedColumnSns = null;
                }
            } else {
                log.info("【报告查询】未触发SAP过滤：searchParams不包含RFC相关字段");
            }

            // 本地查询
            List<String> localMatchedColumnSns = null;
            boolean hasColumnSearchParams = (
                    searchParams.get("mode") != null
                            && StringUtils.hasText(searchParams.get("mode").toString())
                            && !"ALL".equalsIgnoreCase(searchParams.get("mode").toString())
                            && !"all".equalsIgnoreCase(searchParams.get("mode").toString())
            )
                    || hasParam(searchParams, "GI_AUFNR")
                    || hasParam(searchParams, "aufnr")
                    || hasParam(searchParams, "productSn")
                    || hasParam(searchParams, "columnSn")
                    || hasParam(searchParams, "productionDateStart")
                    || hasParam(searchParams, "productionDateEnd")
                    || hasParam(searchParams, "expiryDateStart")
                    || hasParam(searchParams, "expiryDateEnd")
                    || hasParam(searchParams, "inspectionDateStart")
                    || hasParam(searchParams, "inspectionDateEnd");

            if (hasColumnSearchParams) {
                localMatchedColumnSns = findMatchedColumnSns(searchParams);
                log.info("【报告查询】本地柱子匹配 columnSn 数量: {}", localMatchedColumnSns == null ? 0 : localMatchedColumnSns.size());
                if (CollectionUtils.isEmpty(localMatchedColumnSns)) {
                    log.info("【报告查询】本地柱子匹配为空，本次报告查询返回空结果（可能为：本地无柱子/参数不匹配）");
                    return new ReportQueryBuildResult(queryWrapper, true, sapWarning);
                }
            }

            // sap和本地查询结果取交集
            if (sapMatchedColumnSns != null && localMatchedColumnSns != null) {
                Set<String> sapSet = new HashSet<>(sapMatchedColumnSns);
                matchedColumnSns = localMatchedColumnSns.stream().filter(sapSet::contains).collect(Collectors.toList());
                log.info("【报告查询】SAP∩本地 交集数量: {}", matchedColumnSns == null ? 0 : matchedColumnSns.size());
                if (CollectionUtils.isEmpty(matchedColumnSns)) {
                    log.info("【报告查询】SAP 与本地交集为空，本次报告查询返回空结果（可能为：SAP有数据但本地无对应柱子）");
                    return new ReportQueryBuildResult(queryWrapper, true, sapWarning);
                }
            } else if (sapMatchedColumnSns != null) {
                matchedColumnSns = sapMatchedColumnSns;
            } else if (localMatchedColumnSns != null) {
                matchedColumnSns = localMatchedColumnSns;
            }

            if (matchedColumnSns != null) {
                queryWrapper.in(Report::getColumnSn, matchedColumnSns);
            }

            // 层析柱序列号（对外以 productSn 为主：同时支持按 columnSn / productSn 模糊搜索）
            if (StringUtils.hasText((String) searchParams.get("columnSn"))) {
                String snLike = (String) searchParams.get("columnSn");
                queryWrapper.and(w -> w.like(Report::getColumnSn, snLike).or().like(Report::getProductSn, snLike));
            }
            // 报告类型
            if (StringUtils.hasText((String) searchParams.get("reportType"))) {
                queryWrapper.like(Report::getReportType, searchParams.get("reportType"));
            }

            // 生成时间范围
            if (searchParams.get("startDate") != null && !searchParams.get("startDate").equals("")) {
                LocalDateTime startDate = LocalDate.parse((String) searchParams.get("startDate")).atStartOfDay();
                queryWrapper.ge(Report::getGeneratedAt, startDate);
            }
            if (searchParams.get("endDate") != null && !searchParams.get("endDate").equals("")) {
                LocalDateTime endDate = LocalDate.parse((String) searchParams.get("endDate"))
                        .plusDays(1).atStartOfDay();
                queryWrapper.lt(Report::getGeneratedAt, endDate);
            }
        }

        // 默认按生成时间倒序排序
        queryWrapper.orderByDesc(Report::getGeneratedAt);
        return new ReportQueryBuildResult(queryWrapper, false, sapWarning);
    }

    private List<Report> listReportsBySearchParams(Map<String, Object> searchParams) {
        ReportQueryBuildResult buildResult = buildReportQueryWrapper(searchParams);
        if (buildResult.empty) {
            return Collections.emptyList();
        }
        return list(buildResult.wrapper);
    }

    /**
     * 预览报告
     */
    @LogRecord(
            module = "report",
            type = "preview",
            success = "预览层析柱{{#p0}}的报告",
            fail = "预览层析柱{{#p0}}的报告失败:{{#errorMsg}}",
            bizNo = "{{#p0}}"
    )
    @Override
    public byte[] previewReport(String sn) throws Exception {
        String resolvedColumnSn = resolveColumnSn(sn);
        // 获取当前或最新报告
        Report existingReport = getCurrentReportOrLatest(resolvedColumnSn);
        if (existingReport == null) {
            throw new BusinessException("报告不存在");
        }
        // 仅展示已有报告，不触发生成
        return readReportBytes(existingReport);
    }

    @Override
    public ExistingReportFile readExistingReportFile(String sn) throws IOException {
        if (!StringUtils.hasText(sn)) {
            throw new BusinessException("序列号不能为空");
        }
        String text = sn.trim();

        // 仅基于 report 表查询：兼容传 columnSn / productSn
        Report existingReport = getCurrentReportOrLatestBySn(text);
        if (existingReport == null) {
            throw new BusinessException("报告不存在");
        }

        byte[] bytes = readReportBytes(existingReport);
        String name;
        if (StringUtils.hasText(existingReport.getFileName())) {
            name = existingReport.getFileName().trim();
        } else if (StringUtils.hasText(existingReport.getProductSn())) {
            name = existingReport.getProductSn().trim();
        } else if (StringUtils.hasText(existingReport.getColumnSn())) {
            name = existingReport.getColumnSn().trim();
        } else {
            name = text;
        }
        if (!name.toLowerCase().endsWith(".pdf")) {
            name = name + ".pdf";
        }
        return new ExistingReportFile(bytes, name);
    }

    @Override
    public void writeReportsZipBySearchParams(Map<String, Object> searchParams, OutputStream outputStream) throws IOException {
        try (ZipOutputStream zos = new ZipOutputStream(outputStream)) {
            List<Report> reports = listReportsBySearchParams(searchParams);
            Map<String, Integer> nameCount = new LinkedHashMap<>();

            for (Report report : reports) {
                if (report == null || !StringUtils.hasText(report.getStoragePath())) {
                    continue;
                }
                Path filePath = Paths.get(report.getStoragePath());
                if (!Files.exists(filePath)) {
                    continue;
                }

                String entryName = resolveZipEntryName(report);
                try (InputStream in = new BufferedInputStream(Files.newInputStream(filePath))) {
                    ReportZipUtils.putEntry(zos, entryName, nameCount, in);
                }
            }
            zos.finish();
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
    }

    private String resolveZipEntryName(Report report) {
        if (report != null && StringUtils.hasText(report.getFileName())) {
            String name = report.getFileName().trim();
            return name;
        }
        if (report != null && StringUtils.hasText(report.getStoragePath())) {
            try {
                Path p = Paths.get(report.getStoragePath());
                Path fileName = p.getFileName();
                if (fileName != null && StringUtils.hasText(fileName.toString())) {
                    return fileName.toString();
                }
            } catch (Exception ignored) {
            }
        }
        return "report.pdf";
    }

    // 判断某个key是否有值
    private boolean hasParam(Map<String, Object> params, String key) {
        if (params == null) {
            return false;
        }
        Object value = params.get(key);
        if (value == null) {
            return false;
        }
        if (value instanceof String s) {
            return StringUtils.hasText(s);
        }
        return StringUtils.hasText(value.toString());
    }

    // 判断是否需要走 SAP RFC 查询（用于通过 SAP 返回的 GERNR 列表过滤报告）
    private boolean hasSapRfcParams(Map<String, Object> params) {
        return hasParam(params, "GI_VBELN")
                || hasParam(params, "GI_AUFNR")
                || hasParam(params, "GI_RSNUM")
                || hasParam(params, "GI_ZDH")
                || hasParam(params, "GI_ZBHLS");
    }

    // 根据sap参数查询匹配的层析柱序列号
     private List<String> querySapMatchedColumnSns(Map<String, Object> searchParams) {
        var result = zsd071Client.queryMatchedGernr(searchParams);
        if (!result.isSuccess()) {
            throw new BusinessException(StringUtils.hasText(result.getMessage())
                    ? result.getMessage()
                    : "SAP 未启用或不可用，无法按 SAP 字段查询");
        }
        return result.getData() == null ? Collections.emptyList() : result.getData();
     }

    // 查找匹配的层析柱信息
    private List<String> findMatchedColumnSns(Map<String, Object> searchParams) {
        LambdaQueryWrapper<ChromatographyColumn> columnWrapper = new LambdaQueryWrapper<>();

        // 工单号（本地字段：chromatography_columns.aufnr）
        // 兼容前端传 GI_AUFNR（SAP 参数）或直接传 aufnr
        if (hasParam(searchParams, "GI_AUFNR")) {
            String aufnr = String.valueOf(searchParams.get("GI_AUFNR")).trim();
            if (StringUtils.hasText(aufnr)) {
                columnWrapper.eq(ChromatographyColumn::getAufnr, aufnr);
            }
        } else if (hasParam(searchParams, "aufnr")) {
            String aufnr = String.valueOf(searchParams.get("aufnr")).trim();
            if (StringUtils.hasText(aufnr)) {
                columnWrapper.eq(ChromatographyColumn::getAufnr, aufnr);
            }
        }

        // 自编序列号
        if(searchParams.get("columnSn") != null){
            String snText = String.valueOf(searchParams.get("columnSn"));
            if (StringUtils.hasText(snText)) {
                String resolved = resolveColumnSn(snText);
                columnWrapper.eq(ChromatographyColumn::getColumnSn, resolved);
            }
        }

        // 成品序列号
        if(searchParams.get("productSn") != null){
            String snText = String.valueOf(searchParams.get("productSn"));
            if (StringUtils.hasText(snText)) {
                ChromatographyColumn column = chromatographyColumnService.getByProductSn(snText);
                if (column != null && StringUtils.hasText(column.getColumnSn())) {
                    columnWrapper.eq(ChromatographyColumn::getColumnSn, column.getColumnSn());
                }
            }
        }

        // 检测模式
        if(searchParams.get("mode") != null && StringUtils.hasText(searchParams.get("mode").toString()) 
                && !"ALL".equalsIgnoreCase(searchParams.get("mode").toString())){
            columnWrapper.eq(ChromatographyColumn::getMode, searchParams.get("mode"));
        }

        LocalDate productionDateStart = parseLocalDate(searchParams.get("productionDateStart"));
        if (productionDateStart != null) {
            columnWrapper.ge(ChromatographyColumn::getProductionDate, productionDateStart);
        }
        LocalDate productionDateEnd = parseLocalDate(searchParams.get("productionDateEnd"));
        if (productionDateEnd != null) {
            columnWrapper.le(ChromatographyColumn::getProductionDate, productionDateEnd);
        }

        LocalDate expiryDateStart = parseLocalDate(searchParams.get("expiryDateStart"));
        if (expiryDateStart != null) {
            columnWrapper.ge(ChromatographyColumn::getExpiryDate, expiryDateStart);
        }
        LocalDate expiryDateEnd = parseLocalDate(searchParams.get("expiryDateEnd"));
        if (expiryDateEnd != null) {
            columnWrapper.le(ChromatographyColumn::getExpiryDate, expiryDateEnd);
        }

        LocalDate inspectionDateStart = parseLocalDate(searchParams.get("inspectionDateStart"));
        if (inspectionDateStart != null) {
            columnWrapper.ge(ChromatographyColumn::getInspectionDate, inspectionDateStart);
        }
        LocalDate inspectionDateEnd = parseLocalDate(searchParams.get("inspectionDateEnd"));
        if (inspectionDateEnd != null) {
            columnWrapper.le(ChromatographyColumn::getInspectionDate, inspectionDateEnd);
        }

        // 查询符合条件的层析柱，只获取 columnSn 字段
        List<ChromatographyColumn> matchedColumns = chromatographyColumnService.list(columnWrapper);
        
        // 提取 columnSn 列表
        return matchedColumns.stream()
                .map(ChromatographyColumn::getColumnSn)
                .distinct()
                .collect(Collectors.toList());
    }

    private LocalDate parseLocalDate(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDate ld) {
            return ld;
        }
        String text = String.valueOf(value).trim();
        if (!StringUtils.hasText(text)) {
            return null;
        }
        return LocalDate.parse(text);
    }

    /**
     * 仅基于 report 表按 columnSn/productSn 获取当前报告，若无则返回最新报告
     */
    private Report getCurrentReportOrLatestBySn(String sn) {
        Report current = reportMapper.selectOne(new LambdaQueryWrapper<Report>()
                .and(w -> w.eq(Report::getColumnSn, sn).or().eq(Report::getProductSn, sn))
                .eq(Report::getVersion, CURRENT_VERSION)
                .orderByDesc(Report::getGeneratedAt)
                .last("LIMIT 1"));
        if (current != null) return current;
        return reportMapper.selectOne(new LambdaQueryWrapper<Report>()
                .and(w -> w.eq(Report::getColumnSn, sn).or().eq(Report::getProductSn, sn))
                .orderByDesc(Report::getGeneratedAt)
                .last("LIMIT 1"));
    }


    // 入参可能是 productSn 或 columnSn，对外统一接受，内部转换成 columnSn
    private String resolveColumnSn(String sn) {
        if (!StringUtils.hasText(sn)) {
            throw new BusinessException("序列号不能为空");
        }
        String text = sn.trim();

        // 1) 先按 column_sn 尝试（兼容老逻辑）
        if (chromatographyColumnService.exists(text)) {
            return text;
        }

        // 2) 再按 chromatography_columns.product_sn
        ChromatographyColumn byProduct = chromatographyColumnService.getByProductSn(text);
        if (byProduct != null && StringUtils.hasText(byProduct.getColumnSn())) {
            return byProduct.getColumnSn().trim();
        }

        // 3) 再按 sn_mapping.product_sn
        SnMapping mapping = snMappingMapper.selectOne(new LambdaQueryWrapper<SnMapping>()
                .eq(SnMapping::getProductSn, text)
                .last("limit 1"));
        if (mapping != null && StringUtils.hasText(mapping.getColumnSn())) {
            return mapping.getColumnSn().trim();
        }

        // 兜底：保持旧行为，后续会因查不到数据而报错
        return text;
    }


    // 读取报告文件字节数组
    private byte[] readReportBytes(Report report) throws IOException {
        if (report == null) {
            throw new BusinessException("报告不存在");
        }
        if (!StringUtils.hasText(report.getStoragePath())) {
            throw new BusinessException("报告存储路径为空");
        }
        try {
            return Files.readAllBytes(Paths.get(report.getStoragePath()));
        } catch (Exception e) {
            log.error("读取报告文件失败: reportId={}, columnSn={}, path={}", report.getId(), report.getColumnSn(), report.getStoragePath(), e);
            throw e;
        }
    }

    //根据标准判断模板类型
    private TemplateType determineTemplateType(Standard standard) {
        if (standard == null || standard.getStandardType() == null) {
            log.warn("无法确定模板类型，使用默认中文模板");
            return TemplateType.CHINESE;
        }

        return standard.getStandardType().equals(Standard.StandardType.CN)
                ? TemplateType.CHINESE
                : TemplateType.ENGLISH;
    }

    //根据层析柱序列号构建占位符数据
    private Map<String, String> buildPlaceholderMap(ChromatographyColumn column, String columnSn, TemplateType templateType, Standard standard) {
        Map<String, String> placeholders = new HashMap<>();
        if (standard == null) {
            throw new BusinessException("标准数据不能为空");
        }
        if (column == null) {
            throw new BusinessException("层析柱信息不存在");
        }

        // 获取产品信息（复用上层已查询到的column，避免重复查DB）
        fillSapDatesIfMissing(column, columnSn);

        placeholders.put("productName",getValue(standard.getProductName()));
        placeholders.put("productSn", column.getProductSn());
        placeholders.put("productionDate",formatDate(column.getProductionDate()));
        placeholders.put("expiryDate", formatDate(column.getExpiryDate()));
        placeholders.put("inspectionDate",formatDate(column.getInspectionDate()));
        placeholders.put("setTemperature", formatNumber(column.getSetTemperature(), 0));
        placeholders.put("pressure", formatNumber(column.getPressure(), 1));
        placeholders.put("peakTime", formatNumber(column.getPeakTime(), 0));
        placeholders.put("cvValue",getValue(column.getCvValue()));

        // 标准范围值
        placeholders.put("minTemperature", getValue(
                standard.getMinTemperature()
        ));
        placeholders.put("maxTemperature", getValue(
                standard.getMaxTemperature()
        ));
        placeholders.put("minPressure", getValue(
                standard.getMinPressure()
        ));
        placeholders.put("maxPressure", getValue(
                standard.getMaxPressure()
        ));
        placeholders.put("minPeakTime", getValue(
                standard.getMinPeakTime()
        ));
        placeholders.put("maxPeakTime", getValue(
                standard.getMaxPeakTime()
        ));
        placeholders.put("repeatabilityTest",getValue(standard.getRepeatabilityTest()));

        // 地贫380s
        if(templateType == TemplateType.ENGLISH) {
            if(standard.getSeconds() == 380){
                placeholders.put("peakTimeName", "HbA2 Appearance Time");
            }else{
                placeholders.put("peakTimeName", "HbA1c Appearance Time");
            }
        }

        return placeholders;
    }

    // 如果层析柱的生产日期或失效日期缺失，则通过 SAP 查询并填充
    private void fillSapDatesIfMissing(ChromatographyColumn column, String columnSn) {
        if (column == null) {
            throw new BusinessException("层析柱信息不存在");
        }
        boolean needSap = (column.getProductionDate() == null) || (column.getExpiryDate() == null);
        if (!needSap) {
            return;
        }
        if (!StringUtils.hasText(columnSn)) {
            throw new BusinessException("columnSn不能为空");
        }

        // 仅当生产日期/失效日期缺失时才查 SAP（避免每次生成报告都查 SAP）
        log.info("SAP 日期补全: start, columnSn={}, productionDate={}, expiryDate={}",
                columnSn.trim(), column.getProductionDate(), column.getExpiryDate());

        var result = zsd071Client.queryDatesByGernr(columnSn);
        if (!result.isSuccess() || result.getData() == null) {
            throw new BusinessException(StringUtils.hasText(result.getMessage())
                    ? result.getMessage()
                    : ("SAP 未查到该序列号的生产日期/失效日期: " + columnSn.trim()));
        }

        LocalDate productionDate = result.getData().getProductionDate();
        LocalDate expiryDate = result.getData().getExpiryDate();

        // 双保险：避免上游返回 null 导致把空日期写回数据库
        if (productionDate == null || expiryDate == null) {
            throw new BusinessException("SAP 返回的生产日期/失效日期为空: columnSn=" + columnSn.trim()
                    + ", productionDate=" + productionDate + ", expiryDate=" + expiryDate);
        }

        boolean changed = false;
        if (column.getProductionDate() == null) {
            column.setProductionDate(productionDate);
            changed = true;
        }
        if (column.getExpiryDate() == null) {
            column.setExpiryDate(expiryDate);
            changed = true;
        }
        if (changed) {
            chromatographyColumnService.updateById(column);
        }
    }


    // 获取值
    private String getValue(Object value) {
        return value != null ? value.toString() : "";
    }

    // 格式化数字
    private String formatNumber(Object value, int scale) {
        if (value == null) {
            return "";
        }
        try {
            BigDecimal bd;
            if (value instanceof BigDecimal) {
                bd = (BigDecimal) value;
            } else if (value instanceof Number) {
                bd = new BigDecimal(value.toString());
            } else {
                String s = value.toString();
                if (!StringUtils.hasText(s)) {
                    return "";
                }
                bd = new BigDecimal(s.trim());
            }
            return bd.setScale(scale, RoundingMode.HALF_UP).toPlainString();
        } catch (Exception ignore) {
            return getValue(value);
        }
    }

    // 格式化日期
    private String formatDate(LocalDate date) {
        return date != null ? date.format(DATE_FORMATTER) : "";
    }

}