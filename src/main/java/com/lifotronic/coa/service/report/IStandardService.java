package com.lifotronic.coa.service.report;

import com.baomidou.mybatisplus.extension.service.IService;
import com.lifotronic.coa.entity.Column.Standard;

import java.util.List;

public interface IStandardService extends IService<Standard> {
    /**
     * 根据层析柱序列号和秒数获取标准配置
     */
    Standard getColumnStandard(String columnSn);


    /**
     * 新增层析柱标准
     */
    boolean addColumnStandard(Standard standard);

    /**
     * 修改层析柱标准
     */
    boolean updateColumnStandard(Standard standard);

    /**
     * 标准/模板管理：按条件列出标准（条件都可选）
     */
    List<Standard> listStandards(String columnPrefix, Integer seconds, Standard.StandardType standardType);
}
