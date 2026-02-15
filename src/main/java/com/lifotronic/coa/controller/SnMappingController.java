package com.lifotronic.coa.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lifotronic.coa.annotation.LogRecord;
import com.lifotronic.coa.common.exception.BusinessException;
import com.lifotronic.coa.domain.dto.response.ApiResult;
import com.lifotronic.coa.entity.Column.SnMapping;
import com.lifotronic.coa.service.sn.ISnMappingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Locale;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/sn-mapping")
@RequiredArgsConstructor
@Tag(name = "序列号映射")
public class SnMappingController {

    private final ISnMappingService snMappingService;

    @LogRecord(
            module = "sn-mapping",
            type = "import",
            success = "成功导入序列号映射文件",
            fail = "导入序列号映射文件失败，{{#errorMsg}} ",
            bizNo = "sn-mapping-import"
    )
    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "导入序列号映射（xlsx）")
    public ApiResult importXlsx(
            @Parameter(
                    description = "xlsx文件",
                    required = true,
                    content = @Content(mediaType = MediaType.MULTIPART_FORM_DATA_VALUE, schema = @Schema(type = "string", format = "binary"))
            )
            @RequestPart("file") MultipartFile file
    ) {
        if (file == null || file.isEmpty()) {
            return ApiResult.fail("文件为空");
        }
        String filename = file.getOriginalFilename();
        if (!StringUtils.hasText(filename) || !filename.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            return ApiResult.fail("仅支持.xlsx文件");
        }

        try {
            Map<String, Object> result = snMappingService.importXlsx(file);
            return ApiResult.ok(result);
        } catch (BusinessException e) {
            return ApiResult.fail(e.getMessage());
        }
    }

    @GetMapping("/unmatched")
    @Operation(summary = "获取未匹配的序列号映射列表")
    public ApiResult getUnmatchedMappings(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String batchId,
            @RequestParam(required = false) Boolean all,
            @RequestParam(required = false) String keyword
    ) {
        try {
            Page<SnMapping> page = new Page<>(pageNum, pageSize);
            Page<SnMapping> result = snMappingService.findUnmatchedMappings(page, batchId, all, keyword);
            return ApiResult.ok(result.getRecords(), result.getTotal());
        } catch (BusinessException e) {
            return ApiResult.fail(e.getMessage());
        }
    }
}
