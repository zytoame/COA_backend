package com.lifotronic.coa.service.report;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.lifotronic.coa.entity.Column.Report;
import com.lifotronic.coa.domain.dto.response.ReportView;
import lombok.Getter;

import java.io.IOException;
import java.io.OutputStream;
import java.util.Map;

public interface IReportService extends IService<Report> {

    @Getter
    class ExistingReportFile {
        private final byte[] bytes;
        private final String fileName;

        public ExistingReportFile(byte[] bytes, String fileName) {
            this.bytes = bytes;
            this.fileName = fileName;
        }

    }
    /**
     * 根据层析柱序列号生成报告（支持模式：备份后覆盖/仅覆盖/清空历史后覆盖）
     */
    byte[] generateChromatographyReport(String sn, String mode) throws Exception;

    /**
     * 下载报告（增加下载次数）
     */
    byte[] downloadReport(String sn) throws IOException;

    /**
     * 获取报告的数据
     */
    Map<String, Object> getColumnStatistics();

    /**
     * 动态查询报告，返回包含层析柱信息的视图
     */
    Page<ReportView> searchReports(Page<Report> page, Map<String, Object> searchParams);

    /**
     * 预览报告
     */
    byte[] previewReport(String sn) throws Exception;

    /**
     * 仅读取已有报告内容（不触发生成、不增加下载次数）
     */
    ExistingReportFile readExistingReportFile(String sn) throws IOException;

    /**
     * 根据搜索条件查询下载全部报告
     */
    void writeReportsZipBySearchParams(Map<String, Object> searchParams, OutputStream outputStream) throws IOException;

    /**
     * 删除报告（删除数据库记录，并删除报告文件）
     */
    void deleteReport(Long reportId);
}
