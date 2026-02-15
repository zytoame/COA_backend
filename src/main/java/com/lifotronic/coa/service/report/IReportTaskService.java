package com.lifotronic.coa.service.report;

import com.lifotronic.coa.service.report.impl.ReportTaskService;

import java.io.File;
import java.util.List;
import java.util.Map;

public interface IReportTaskService {

    Map<String, Object> submitGenerateOnlyTask(List<String> sns, String mode);

    Map<String, Object> submitGenerateZipTask(List<String> sns, String mode);

    Map<String, Object> submitZipExistingTask(List<String> sns);

    ReportTaskService.ReportTaskInfo getTask(String taskId);

    File getZipFileOrThrow(String taskId);
}
