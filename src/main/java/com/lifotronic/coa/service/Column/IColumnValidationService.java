package com.lifotronic.coa.service.Column;


import com.lifotronic.coa.domain.dto.ThalassemiaDataDTO;
import com.lifotronic.coa.domain.dto.response.validation.ColumnValidationResult;
import com.lifotronic.coa.domain.dto.GlycationDataDTO;

import java.math.BigDecimal;

public interface IColumnValidationService {
    /**
     * 验证糖化层析柱是否合格
     */
    ColumnValidationResult validateGlycationColumn(GlycationDataDTO data);

    /**
     * 验证地贫层析柱是否合格
     */
    ColumnValidationResult validateThalassemiaColumn(ThalassemiaDataDTO data);


    /**
     * 判断单个指标是否在标准范围内
     */
    boolean isValueRange(BigDecimal value, BigDecimal min, BigDecimal max);
}
