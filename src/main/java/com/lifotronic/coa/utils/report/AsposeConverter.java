package com.lifotronic.coa.utils.report;

import com.aspose.words.Document;
import com.aspose.words.FontSettings;
import com.aspose.words.IWarningCallback;
import com.aspose.words.PdfCompliance;
import com.aspose.words.PdfSaveOptions;
import com.aspose.words.WarningInfo;
import com.aspose.words.WarningType;
import lombok.extern.slf4j.Slf4j;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;

@Slf4j
public class AsposeConverter {
    static {
        registerWord2412();
    }

    private static void logDocumentFontInfos(Document doc) {
        if (!log.isInfoEnabled() || doc == null) {
            return;
        }
        try {
            var infos = doc.getFontInfos();
            if (infos == null || infos.getCount() <= 0) {
                return;
            }
            int sample = Math.min(infos.getCount(), 30);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < sample; i++) {
                var fi = infos.get(i);
                if (fi == null) {
                    continue;
                }
                if (sb.length() > 0) {
                    sb.append(", ");
                }
                sb.append(fi.getName());
            }
            log.info("Aspose 文档字体引用列表(最多{}个): {}", sample, sb);
        } catch (Exception e) {
            log.debug("Aspose 获取文档字体列表失败: {}", e.getMessage());
        }
    }

    private static IWarningCallback buildWarningCallback() {
        return new IWarningCallback() {
            @Override
            public void warning(WarningInfo info) {
                if (info == null) {
                    return;
                }
                if (info.getWarningType() == WarningType.FONT_SUBSTITUTION) {
                    log.warn("Aspose 字体替换: {}", info.getDescription());
                    return;
                }
                log.info("Aspose 警告: type={}, desc={}", info.getWarningType(), info.getDescription());
            }
        };
    }

    public static byte[] wordToPdf(Path docxPath) throws Exception {
        if (docxPath == null) {
            throw new IllegalArgumentException("docxPath不能为空");
        }
        InputStream in = null;
        Document doc = null;
        ByteArrayOutputStream out = null;
        try {
            in = new FileInputStream(docxPath.toFile());
            doc = new Document(in);

            FontSettings fontSettings = new FontSettings();
            fontSettings.setFontsFolders(new String[]{
                    "/usr/share/fonts",
                    "/usr/local/share/fonts",
                    "/app/fonts"
            }, true);
            doc.setFontSettings(fontSettings);

            doc.setWarningCallback(buildWarningCallback());
            log.info("Aspose FontsFolders: /usr/share/fonts, /usr/local/share/fonts, /app/fonts");
            logDocumentFontInfos(doc);

            out = new ByteArrayOutputStream();

            PdfSaveOptions options = new PdfSaveOptions();
            options.setCompliance(PdfCompliance.PDF_17);
            doc.save(out, options);
            return out.toByteArray();
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Exception e) {
                    log.error("关闭InputStream失败", e);
                }
            }
            if (out != null) {
                try {
                    out.close();
                } catch (Exception e) {
                    log.error("关闭OutputStream失败", e);
                }
            }
            doc = null;
        }
    }

    public static byte[] wordToPdf(byte[] reportBytes) throws Exception {
        log.info("开始将word转换为pdf");
        InputStream in = null;
        Document doc = null;
        ByteArrayOutputStream out = null;
        try {
            in = new ByteArrayInputStream(reportBytes);
            doc = new Document(in);

            FontSettings fontSettings = new FontSettings();
            fontSettings.setFontsFolders(new String[]{
                    "/usr/share/fonts",
                    "/usr/local/share/fonts",
                    "/app/fonts"
            }, true);
            doc.setFontSettings(fontSettings);

            doc.setWarningCallback(buildWarningCallback());
            log.info("Aspose 字体文件夹: /usr/share/fonts, /usr/local/share/fonts, /app/fonts");
            logDocumentFontInfos(doc);

            out = new ByteArrayOutputStream();

            // 创建PDF保存选项
            PdfSaveOptions options = new PdfSaveOptions();
            // 设置PDF各种选项
            options.setCompliance(PdfCompliance.PDF_17);
            // 将文档保存为PDF
            doc.save(out, options);
            log.info("word转换为pdf成功，PDF大小：{} 字节", out.size());

            return out.toByteArray();
        } finally {
            // 手动关闭资源
            if (in != null) {
                try {
                    in.close();
                } catch (Exception e) {
                    log.error("关闭InputStream失败", e);
                }
            }
            if (out != null) {
                try {
                    out.close();
                } catch (Exception e) {
                    log.error("关闭OutputStream失败", e);
                }
            }
            if (doc != null) {
                try {

                } catch (Exception ignored) {

                }
                doc = null;
            }
        }
    }

    public static void registerWord2412() {
        try {
            Class<?> zzodClass = Class.forName("com.aspose.words.zzod");
            Constructor<?> constructor = zzodClass.getDeclaredConstructors()[0];
            constructor.setAccessible(true);
            Object instance = constructor.newInstance(null,null);
            Field zzWws = zzodClass.getDeclaredField("zzWws");
            zzWws.setAccessible(true);
            zzWws.set(instance, 1);
            Field zzVZC = zzodClass.getDeclaredField("zzVZC");
            zzVZC.setAccessible(true);
            zzVZC.set(instance, 1);

            Class<?> zz83Class = Class.forName("com.aspose.words.zz83");
            constructor.setAccessible(true);
            constructor.newInstance(null,null);

            Field zzZY4 = zz83Class.getDeclaredField("zzZY4");
            zzZY4.setAccessible(true);
            ArrayList<Object> zzwPValue = new ArrayList<>();
            zzwPValue.add(instance);
            zzZY4.set(null, zzwPValue);

            Class<?> zzXuRClass = Class.forName("com.aspose.words.zzXuR");
            Field zzWE8 = zzXuRClass.getDeclaredField("zzWE8");
            zzWE8.setAccessible(true);
            zzWE8.set(null, 128);
            Field zzZKj = zzXuRClass.getDeclaredField("zzZKj");
            zzZKj.setAccessible(true);
            zzZKj.set(null, false);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
