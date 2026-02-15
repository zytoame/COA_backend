package com.lifotronic.coa.service.Column.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lifotronic.coa.entity.Column.ReagentInfo;
import com.lifotronic.coa.mapper.Column.ReagentInfoMapper;
import com.lifotronic.coa.service.Column.IReagentInfoService;
import org.springframework.stereotype.Service;


@Service
public class ReagentInfoServiceImpl extends ServiceImpl<ReagentInfoMapper, ReagentInfo> implements IReagentInfoService {
    @Override
    public Page<ReagentInfo> findByBatchNo(Page<ReagentInfo> page, String batchNo) {
        return page(page, new LambdaQueryWrapper<ReagentInfo>()
                .eq(ReagentInfo::getReagentBatchNo, batchNo));
    }

    @Override
    public Page<ReagentInfo> findByColumnSn(Page<ReagentInfo> page, String columnSn) {
        return page(page, new LambdaQueryWrapper<ReagentInfo>()
                .eq(ReagentInfo::getColumnSn, columnSn));
    }

    @Override
    public Page<ReagentInfo> findByReagentType(Page<ReagentInfo> page, String reagentType) {
        return page(page, new LambdaQueryWrapper<ReagentInfo>()
                .eq(ReagentInfo::getReagentType, reagentType));
    }

    @Override
    public Page<ReagentInfo> findByColumnAndType(Page<ReagentInfo> page, String columnSn, String reagentType) {
        return page(page, new LambdaQueryWrapper<ReagentInfo>()
                .eq(ReagentInfo::getColumnSn, columnSn)
                .eq(ReagentInfo::getReagentType, reagentType));
    }
}
