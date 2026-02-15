package com.lifotronic.coa.utils.report;

import com.lifotronic.coa.common.exception.BusinessException;
import com.lifotronic.coa.entity.SignatureSettings;
import com.lifotronic.coa.service.report.impl.ReportServiceImpl;
import com.lifotronic.coa.service.signature.ISignatureSettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.util.Units;
import org.apache.poi.xwpf.usermodel.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReportRenderer {
    private final ISignatureSettingsService signatureSettingsService;

    private static final long SIGNATURE_CACHE_TTL_MS = 60_000;
    private volatile SignatureSettings signatureSettingsCache;
    private volatile long signatureSettingsCacheAtMs;
    private final ConcurrentMap<String, byte[]> signaturePngBytesCache = new ConcurrentHashMap<>();

    @Value("${file.storage.signature-path}")
    private String signatureBasePath;

    // 从模板DOCX生成PDF字节数组
    public byte[] generatePdfBytesFromTemplateDocx(Path templateFile,
                                                   String columnSn,
                                                   ReportServiceImpl.TemplateType templateType,
                                                   Map<String, String> placeholders) throws Exception {
        // 记录开始时间
        long startNs = System.nanoTime();
        // 记录开始内存使用情况
        long memStart = usedMemoryBytes();
        // 打开模板文件
        try (InputStream is = Files.newInputStream(templateFile);
             // 创建XWPFDocument实例
             XWPFDocument document = new XWPFDocument(is);
             OutputStream ignore = OutputStream.nullOutputStream()) {

            // 记录打开模板文件耗时和内存使用情况
            long openCostMs = (System.nanoTime() - startNs) / 1_000_000;
            log.info("报告生成阶段: docx_opened, columnSn={}, templateType={}, costMs={}, usedMemMB={}",
                    columnSn, templateType, openCostMs, bytesToMb(usedMemoryBytes()));

            // 记录替换占位符开始时间
            long replaceStartNs = System.nanoTime();
            // 替换占位符
            replacePlaceholders(document, placeholders);
            // 计算耗时
            long replaceCostMs = (System.nanoTime() - replaceStartNs) / 1_000_000;
            log.info("报告生成阶段: placeholders_replaced, columnSn={}, costMs={}, usedMemMB={}",
                    columnSn, replaceCostMs, bytesToMb(usedMemoryBytes()));

            // 记录应用签名开始时间
            long signStartNs = System.nanoTime();
            // 应用签名图片
            applyGlobalSignatureImages(document, templateType);
            // 计算耗时
            long signCostMs = (System.nanoTime() - signStartNs) / 1_000_000;
            log.info("报告生成阶段: signature_applied, columnSn={}, costMs={}, usedMemMB={}",
                    columnSn, signCostMs, bytesToMb(usedMemoryBytes()));

            // 创建临时文件
            Path tmpDocx = Files.createTempFile("coa-report-", ".docx");
            try {
                // 记录写入docx文件开始时间
                long docWriteStartNs = System.nanoTime();
                // 写入docx文件
                try (OutputStream os = Files.newOutputStream(tmpDocx)) {
                    document.write(os);
                }
                // 计算耗时
                long docWriteCostMs = (System.nanoTime() - docWriteStartNs) / 1_000_000;
                // 获取文件大小
                long docxSize = 0L;
                try {
                    docxSize = Files.size(tmpDocx);
                } catch (Exception ignoreSize) {
                }
                log.info("报告生成阶段: docx_file_ready, columnSn={}, costMs={}, docxFileSize={}, usedMemMB={}",
                        columnSn, docWriteCostMs, docxSize, bytesToMb(usedMemoryBytes()));

                // 记录转换为PDF开始时间
                long convertStartNs = System.nanoTime();
                // 转换为PDF
                byte[] pdfBytes = AsposeConverter.wordToPdf(tmpDocx);
                // 计算耗时
                long convertCostMs = (System.nanoTime() - convertStartNs) / 1_000_000;
                // 获取内存使用情况
                long memEnd = usedMemoryBytes();
                log.info("报告生成阶段: pdf_converted, columnSn={}, costMs={}, pdfBytesLen={}, usedMemMB={}, deltaMemMB={}",
                        columnSn, convertCostMs, pdfBytes.length, bytesToMb(memEnd), bytesToMb(memEnd - memStart));

                return pdfBytes;
            } finally {
                // 删除临时文件
                try {
                    Files.deleteIfExists(tmpDocx);
                } catch (Exception ignoreDelete) {
                }
            }
        }
    }

    // 获取当前JVM已使用内存（字节）
    private static long usedMemoryBytes() {
        Runtime rt = Runtime.getRuntime();
        return rt.totalMemory() - rt.freeMemory();
    }

    // 字节转换为MB
    private static long bytesToMb(long bytes) {
        return bytes <= 0 ? 0 : bytes / 1024 / 1024;
    }

    // 替换文档中的占位符
    private void replacePlaceholders(XWPFDocument document, Map<String, String> placeholders) {
        // 替换段落中的占位符
        replaceInParagraphKeepFormat(document.getParagraphs(), placeholders);

        // 替换表格中的占位符
        for (XWPFTable table : document.getTables()) {
            replaceInTable(table, placeholders);
        }
    }

    //替换段落中的占位符，同时保留原始格式
    private void replaceInParagraphKeepFormat(List<XWPFParagraph> paragraphs, Map<String, String> placeholders) {
        try {
            for (XWPFParagraph paragraph : paragraphs) {
                List<XWPFRun> runs = paragraph.getRuns();
                if (runs == null || runs.isEmpty()) return;

                // 遍历所有run，查找并替换占位符
                for (XWPFRun run : runs) {
                    String text = run.getText(0);
                    if (text != null && text.contains("${") && text.contains("}")) {
                        // 替换文本，保留原有样式
                        String replacedText = replaceTextInRun(text, placeholders);
                        if (!replacedText.equals(text)) {
                            // 直接设置新文本，样式会自动保留
                            run.setText(replacedText, 0);
                            return;
                        }
                    }
                }
                // 如果简单替换没成功，可能是占位符跨多个run
                replaceCrossRunPlaceholderSmart(paragraph, placeholders);
            }
        } catch (Exception e) {
            log.error("替换段落占位符失败: {}", e.getMessage(), e);
            for (XWPFParagraph paragraph : paragraphs) {
                // 回退到简单替换 - 重新获取runs
                List<XWPFRun> currentRuns = paragraph.getRuns();
                if (currentRuns != null) {
                    // 获取完整段落文本
                    StringBuilder fullText = new StringBuilder();
                    for (XWPFRun run : currentRuns) {
                        String text = run.getText(0);
                        if (text != null) {
                            fullText.append(text);
                        }
                    }

                    String paragraphText = fullText.toString();
                    String replacedText = replaceTextInRun(paragraphText, placeholders);

                    boolean hasPicture = currentRuns.stream().anyMatch(this::isVisualRun);
                    if (!hasPicture) {
                        // 清空并重新添加
                        for (int i = currentRuns.size() - 1; i >= 0; i--) {
                            paragraph.removeRun(i);
                        }

                        XWPFRun newRun = paragraph.createRun();
                        newRun.setText(replacedText);
                        newRun.setFontSize(11);
                        newRun.setFontFamily("Calibri");
                    } else {
                        // 段落内有图片/绘图run时，不能 removeRun，否则会把电子章等图片一起删掉
                        XWPFRun firstTextRun = null;
                        for (XWPFRun r : currentRuns) {
                            if (r == null) continue;
                            if (isVisualRun(r)) {
                                continue;
                            }
                            if (firstTextRun == null) {
                                firstTextRun = r;
                            } else {
                                String t = r.getText(0);
                                if (t != null) {
                                    r.setText("", 0);
                                }
                            }
                        }
                        if (firstTextRun != null) {
                            firstTextRun.setText(replacedText, 0);
                        }
                    }
                }
            }
        }
    }

    // 替换表格中的占位符
    private void replaceInTable(XWPFTable table, Map<String, String> placeholders) {
        for (XWPFTableRow row : table.getRows()) {
            for (XWPFTableCell cell : row.getTableCells()) {
                // 使用新的方法替换，保留格式
                replaceInParagraphKeepFormat(cell.getParagraphs(), placeholders);
            }
        }
    }

    // 替换单个run中的文本
    private String replaceTextInRun(String text, Map<String, String> placeholders) {
        String result = text;
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            String placeholder = "${" + entry.getKey() + "}";
            result = result.replace(placeholder, entry.getValue());
        }
        return result;
    }

    //智能处理跨run的占位符，保留占位符位置的样式
    private void replaceCrossRunPlaceholderSmart(XWPFParagraph paragraph, Map<String, String> placeholders) {
        List<XWPFRun> runs = paragraph.getRuns();
        if (runs == null || runs.isEmpty()) return;

        boolean hasPicture = runs.stream().anyMatch(this::isVisualRun);
        if (hasPicture) {
            replaceCrossRunPlaceholderInPlace(paragraph, placeholders);
            return;
        }

        // 1. 收集整个段落的文本和run信息
        StringBuilder fullText = new StringBuilder();
        List<RunStyleInfo> styleInfos = new ArrayList<>();

        for (int i = 0; i < runs.size(); i++) {
            XWPFRun run = runs.get(i);
            String text = run.getText(0);
            if (text != null) {
                int start = fullText.length();
                fullText.append(text);
                int end = fullText.length();

                // 保存样式信息（在清除前获取）
                RunStyleInfo styleInfo = new RunStyleInfo();
                styleInfo.index = i;
                styleInfo.start = start;
                styleInfo.end = end;
                styleInfo.text = text;

                // 安全获取样式信息
                try {
                    styleInfo.fontFamily = run.getFontFamily();
                    styleInfo.fontSize = run.getFontSize();
                    styleInfo.isBold = run.isBold();
                    styleInfo.isItalic = run.isItalic();
                    styleInfo.color = run.getColor();
                } catch (Exception e) {
                    log.warn("获取run样式失败，使用默认值: {}", e.getMessage());
                    styleInfo.fontFamily = "Calibri";
                    styleInfo.fontSize = 11;
                    styleInfo.isBold = false;
                    styleInfo.isItalic = false;
                }

                styleInfos.add(styleInfo);
            }
        }

        String originalText = fullText.toString();

        // 2. 检查是否有占位符需要替换
        boolean hasPlaceholder = false;
        for (String key : placeholders.keySet()) {
            if (originalText.contains("${" + key + "}")) {
                hasPlaceholder = true;
                break;
            }
        }

        if (!hasPlaceholder) {
            return;
        }

        // 3. 清空原有runs
        for (int i = runs.size() - 1; i >= 0; i--) {
            paragraph.removeRun(i);
        }

        // 4. 重新构建runs，使用保存的样式信息
        int lastIndex = 0;

        while (lastIndex < originalText.length()) {
            // 查找下一个占位符
            PlaceholderInfo placeholder = findNextPlaceholder(originalText, lastIndex, placeholders);

            if (placeholder == null) {
                // 没有更多占位符，添加剩余文本
                String remaining = originalText.substring(lastIndex);
                if (!remaining.isEmpty()) {
                    XWPFRun newRun = paragraph.createRun();
                    newRun.setText(remaining);
                    applyStyleForPosition(newRun, lastIndex, styleInfos);
                }
                break;
            }

            // 添加占位符之前的文本
            if (placeholder.start > lastIndex) {
                String before = originalText.substring(lastIndex, placeholder.start);
                XWPFRun newRun = paragraph.createRun();
                newRun.setText(before);
                applyStyleForPosition(newRun, lastIndex, styleInfos);
            }

            // 添加替换后的文本
            XWPFRun newRun = paragraph.createRun();
            newRun.setText(placeholder.replacement);
            applyStyleForPosition(newRun, placeholder.start, styleInfos);

            lastIndex = placeholder.end;
        }
    }

    // 直接在原有runs中替换跨run的占位符
    private void replaceCrossRunPlaceholderInPlace(XWPFParagraph paragraph, Map<String, String> placeholders) {
        while (true) {
            List<XWPFRun> runs = paragraph.getRuns();
            if (runs == null || runs.isEmpty()) return;

            StringBuilder fullText = new StringBuilder();
            for (XWPFRun run : runs) {
                String t = run.getText(0);
                if (t != null) {
                    fullText.append(t);
                }
            }

            String originalText = fullText.toString();
            PlaceholderInfo placeholder = findNextPlaceholder(originalText, 0, placeholders);
            if (placeholder == null) {
                return;
            }

            int idx = placeholder.start;
            int endIdx = placeholder.end;
            int pos = 0;
            int startRun = -1;
            int endRun = -1;
            int startRunPos = 0;
            int endRunPos = 0;
            for (int i = 0; i < runs.size(); i++) {
                String t = runs.get(i).getText(0);
                int len = (t == null) ? 0 : t.length();
                int next = pos + len;
                if (startRun < 0 && idx < next) {
                    startRun = i;
                    startRunPos = pos;
                }
                if (startRun >= 0 && endIdx <= next) {
                    endRun = i;
                    endRunPos = pos;
                    break;
                }
                pos = next;
            }
            if (startRun < 0) {
                return;
            }
            if (endRun < 0) {
                endRun = runs.size() - 1;
                endRunPos = pos;
            }

            XWPFRun start = runs.get(startRun);
            XWPFRun end = runs.get(endRun);
            String startText = start.getText(0);
            String endText = end.getText(0);
            startText = (startText == null) ? "" : startText;
            endText = (endText == null) ? "" : endText;

            int startOffset = Math.max(0, idx - startRunPos);
            int endOffset = Math.max(0, endIdx - endRunPos);

            String prefix = startText.substring(0, Math.min(startOffset, startText.length()));
            String suffix;
            if (startRun == endRun) {
                suffix = startText.substring(Math.min(endOffset, startText.length()));
            } else {
                suffix = endText.substring(Math.min(endOffset, endText.length()));
            }

            start.setText(prefix + placeholder.replacement, 0);
            for (int i = startRun + 1; i <= endRun; i++) {
                XWPFRun r = runs.get(i);
                if (r == null) continue;
                if (isVisualRun(r)) {
                    continue;
                }
                String t = r.getText(0);
                if (t != null) {
                    r.setText("", 0);
                }
            }
            if (startRun == endRun) {
                start.setText(prefix + placeholder.replacement + suffix, 0);
            } else {
                end.setText(suffix, 0);
            }
        }
    }

    // 查找下一个占位符
    private PlaceholderInfo findNextPlaceholder(String text, int startIndex, Map<String, String> placeholders) {
        int earliestStart = Integer.MAX_VALUE;
        String earliestKey = null;
        String earliestReplacement = null;

        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            String placeholder = "${" + entry.getKey() + "}";
            int index = text.indexOf(placeholder, startIndex);
            if (index != -1 && index < earliestStart) {
                earliestStart = index;
                earliestKey = entry.getKey();
                earliestReplacement = entry.getValue();
            }
        }

        if (earliestStart == Integer.MAX_VALUE) {
            return null;
        }

        return new PlaceholderInfo(
                earliestStart,
                earliestStart + ("${" + earliestKey + "}").length(),
                earliestKey,
                earliestReplacement
        );
    }

    // 判断run是否包含图片或绘图等可视内容
    private boolean isVisualRun(XWPFRun run) {
        if (run == null) {
            return false;
        }
        try {
            if (run.getEmbeddedPictures() != null && !run.getEmbeddedPictures().isEmpty()) {
                return true;
            }
        } catch (Exception ignore) {
        }
        try {
            if (run.getCTR() != null) {
                return run.getCTR().sizeOfDrawingArray() > 0
                        || run.getCTR().sizeOfPictArray() > 0
                        || run.getCTR().sizeOfObjectArray() > 0;
            }
        } catch (Exception ignore) {
        }
        return false;
    }

    // 根据位置应用样式
    private void applyStyleForPosition(XWPFRun run, int position, List<RunStyleInfo> styleInfos) {
        if (styleInfos.isEmpty()) {
            // 默认样式
            run.setFontFamily("Calibri");
            run.setFontSize(11);
            return;
        }

        // 查找包含该位置的样式信息
        RunStyleInfo matchedStyle = null;
        for (RunStyleInfo info : styleInfos) {
            if (position >= info.start && position < info.end) {
                matchedStyle = info;
                break;
            }
        }

        // 如果没找到，使用第一个
        if (matchedStyle == null) {
            matchedStyle = styleInfos.get(0);
        }

        // 应用样式
        if (matchedStyle.fontFamily != null) {
            run.setFontFamily(matchedStyle.fontFamily);
        }
        if (matchedStyle.fontSize > 0) {
            run.setFontSize(matchedStyle.fontSize);
        }
        run.setBold(matchedStyle.isBold);
        run.setItalic(matchedStyle.isItalic);
        if (matchedStyle.color != null) {
            run.setColor(matchedStyle.color);
        }
    }

    // 应用全局签名图片
    private void applyGlobalSignatureImages(XWPFDocument document, ReportServiceImpl.TemplateType templateType) {
        SignatureSettings settings = getSignatureSettingsCached();
        if (settings == null) {
            throw new BusinessException("未配置签名信息");
        }
        boolean isEnglish = templateType == ReportServiceImpl.TemplateType.ENGLISH;

        String inspectionKey = isEnglish ? settings.getInspectionSignatureKeyEn() : settings.getInspectionSignatureKey();
        String auditKey = isEnglish ? settings.getAuditSignatureKeyEn() : settings.getAuditSignatureKey();

        if (!StringUtils.hasText(inspectionKey)) {
            throw new BusinessException(isEnglish ? "未配置英文检验员签名" : "未配置检验员签名");
        }
        if (!StringUtils.hasText(auditKey)) {
            throw new BusinessException(isEnglish ? "未配置英文审核签名" : "未配置审核签名");
        }

        Path inspectionPng = Paths.get(signatureBasePath, inspectionKey);
        Path auditPng = Paths.get(signatureBasePath, auditKey);

        replacePicturePlaceholder(document, "${inspectionSignature}", inspectionPng);
        replacePicturePlaceholder(document, "${auditSignature}", auditPng);
    }

    // 获取签名设置，带缓存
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

    // 替换文档中的图片占位符
    private void replacePicturePlaceholder(XWPFDocument document, String placeholder, Path pngPath) {
        if (!Files.exists(pngPath)) {
            throw new BusinessException("签名图片不存在: " + pngPath);
        }

        for (XWPFParagraph paragraph : document.getParagraphs()) {
            if (replacePictureInParagraph(paragraph, placeholder, pngPath)) {
                return;
            }
        }
        for (XWPFTable table : document.getTables()) {
            for (XWPFTableRow row : table.getRows()) {
                for (XWPFTableCell cell : row.getTableCells()) {
                    for (XWPFParagraph paragraph : cell.getParagraphs()) {
                        if (replacePictureInParagraph(paragraph, placeholder, pngPath)) {
                            return;
                        }
                    }
                }
            }
        }
        throw new BusinessException("模板中未找到签名占位符: " + placeholder);
    }

    // 替换段落中的图片占位符
    private boolean replacePictureInParagraph(XWPFParagraph paragraph, String placeholder, Path pngPath) {
        List<XWPFRun> runs = paragraph.getRuns();
        if (runs == null || runs.isEmpty()) {
            return false;
        }

        for (XWPFRun run : runs) {
            String text = run.getText(0);
            if (text != null && text.contains(placeholder)) {
                run.setText(text.replace(placeholder, ""), 0);
                addPngToRun(run, pngPath);
                return true;
            }
        }

        StringBuilder full = new StringBuilder();
        for (XWPFRun run : runs) {
            String t = run.getText(0);
            if (t != null) {
                full.append(t);
            }
        }
        String fullText = full.toString();
        int idx = fullText.indexOf(placeholder);
        if (idx < 0) {
            return false;
        }

        int pos = 0;
        int startRun = -1;
        int endRun = -1;
        for (int i = 0; i < runs.size(); i++) {
            String t = runs.get(i).getText(0);
            int len = (t == null) ? 0 : t.length();
            int next = pos + len;
            if (startRun < 0 && idx < next) {
                startRun = i;
            }
            if (startRun >= 0 && (idx + placeholder.length()) <= next) {
                endRun = i;
                break;
            }
            pos = next;
        }
        if (startRun < 0) {
            return false;
        }
        if (endRun < 0) {
            endRun = runs.size() - 1;
        }

        for (int i = startRun; i <= endRun; i++) {
            XWPFRun r = runs.get(i);
            String t = r.getText(0);
            if (t != null) {
                r.setText("", 0);
            }
        }
        addPngToRun(runs.get(startRun), pngPath);
        return true;
    }

    // 添加图片到run
    private void addPngToRun(XWPFRun run, Path pngPath) {
        int boxWidthEmu = Units.toEMU(60);
        int boxHeightEmu = Units.toEMU(20);
        try {
            byte[] pngBytes = getPngBytesCached(pngPath);
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(pngBytes));
            if (img == null) {
                throw new BusinessException("签名图片解析失败");
            }

            int imgW = img.getWidth();
            int imgH = img.getHeight();
            if (imgW <= 0 || imgH <= 0) {
                throw new BusinessException("签名图片尺寸非法");
            }

            // 在固定框内等比缩放，避免签名被拉伸变形
            long wByH = (long) boxHeightEmu * imgW / imgH;
            long hByW = (long) boxWidthEmu * imgH / imgW;
            int targetW;
            int targetH;
            if (wByH <= boxWidthEmu) {
                targetW = (int) wByH;
                targetH = boxHeightEmu;
            } else {
                targetW = boxWidthEmu;
                targetH = (int) hByW;
            }

            // 插入图片
            try (InputStream is = new ByteArrayInputStream(pngBytes)) {
                run.addPicture(is, Document.PICTURE_TYPE_PNG, pngPath.getFileName().toString(), targetW, targetH);
            }
        } catch (Exception e) {
            throw new BusinessException("插入签名图片失败: " + e.getMessage());
        }
    }

    // 获取PNG图片字节数组，带缓存
    private byte[] getPngBytesCached(Path pngPath) throws IOException {
        String key = pngPath.toAbsolutePath().toString();
        byte[] cached = signaturePngBytesCache.get(key);
        if (cached != null) {
            return cached;
        }
        byte[] bytes = Files.readAllBytes(pngPath);
        signaturePngBytesCache.put(key, bytes);
        return bytes;
    }

    // 辅助类
    // 占位符信息
    static class PlaceholderInfo {
        int start;
        int end;
        String key;
        String replacement;

        PlaceholderInfo(int start, int end, String key, String replacement) {
            this.start = start;
            this.end = end;
            this.key = key;
            this.replacement = replacement;
        }
    }

    // 文本样式信息
    static class RunStyleInfo {
        int index;
        int start;
        int end;
        String text;
        String fontFamily;
        int fontSize;
        boolean isBold;
        boolean isItalic;
        String color;
    }
}
