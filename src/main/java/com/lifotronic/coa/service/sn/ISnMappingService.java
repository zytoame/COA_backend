package com.lifotronic.coa.service.sn;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.lifotronic.coa.entity.Column.SnMapping;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

public interface ISnMappingService {
    Map<String, Object> importXlsx(MultipartFile file);

    Page<SnMapping> findUnmatchedMappings(Page<SnMapping> page, String batchId, Boolean all, String keyword);
}
