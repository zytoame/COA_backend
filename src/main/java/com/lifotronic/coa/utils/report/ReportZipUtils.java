package com.lifotronic.coa.utils.report;

import org.springframework.util.StringUtils;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class ReportZipUtils {

    /**
     * 确保在同一个ZIP包内文件名不重复，若重复则添加(2),(3)...后缀
     */
    public static String dedupeEntryName(String entryName, Map<String, Integer> nameCount) {
        String safe = StringUtils.hasText(entryName) ? entryName : "report.pdf";
        Integer count = nameCount.get(safe);
        if (count == null) {
            nameCount.put(safe, 1);
            return safe;
        }
        nameCount.put(safe, count + 1);

        int dot = safe.lastIndexOf('.');
        String base = dot > 0 ? safe.substring(0, dot) : safe;
        String ext = dot > 0 ? safe.substring(dot) : "";
        return base + "(" + (count + 1) + ")" + ext;
    }

    /**
     * 往ZIP包中添加一个条目，确保文件名不重复
     * @param zos ZIP输出流
     * @param entryName 条目名称
     * @param in 输入流
     * @param nameCount 名称计数器
     * @throws IOException IO异常
     */
    public static void putEntry(ZipOutputStream zos, String entryName, Map<String, Integer> nameCount, InputStream in) throws IOException {
        String safeEntryName = dedupeEntryName(entryName, nameCount);
        zos.putNextEntry(new ZipEntry(safeEntryName));
        in.transferTo(zos);
        zos.closeEntry();
    }

    /**
     * 往ZIP包中添加一个条目，确保文件名不重复
     * @param zos ZIP输出流
     * @param entryName 条目名称
     * @param nameCount 名称计数器
     * @param bytes 字节数组
     * @throws IOException IO异常
     */
    public static void putEntry(ZipOutputStream zos, String entryName, Map<String, Integer> nameCount, byte[] bytes) throws IOException {
        String safeEntryName = dedupeEntryName(entryName, nameCount);
        zos.putNextEntry(new ZipEntry(safeEntryName));
        zos.write(bytes);
        zos.closeEntry();
    }
}
