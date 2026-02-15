package com.lifotronic.coa.service.Glycation;


import com.lifotronic.coa.domain.dto.GlycationDataDTO;

public interface IGlycationDataService {
    /**
     * 保存糖化检测数据
     */
    void saveGlycationData(GlycationDataDTO deviceData);

}
