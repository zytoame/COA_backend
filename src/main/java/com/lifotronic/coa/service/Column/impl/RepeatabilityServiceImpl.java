package com.lifotronic.coa.service.Column.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

import com.lifotronic.coa.entity.Column.Repeatability;
import com.lifotronic.coa.mapper.Column.RepeatabilityMapper;

import com.lifotronic.coa.service.Column.IRepeatabilityService;
import org.springframework.stereotype.Service;


@Service
public class RepeatabilityServiceImpl extends ServiceImpl<RepeatabilityMapper, Repeatability> implements IRepeatabilityService {

    @Override
    public Page<Repeatability> findByColumnSn(Page<Repeatability> page, String columnSn) {
        return page(page, new LambdaQueryWrapper<Repeatability>()
                .eq(Repeatability::getColumnSn, columnSn));
    }

    @Override
    public Page<Repeatability> findByType(Page<Repeatability> page, String type) {
        return page(page, new LambdaQueryWrapper<Repeatability>()
                .eq(Repeatability::getType, type));
    }

    @Override
    public Repeatability findByColumnAndType(String columnSn, String type) {
        return getOne(new LambdaQueryWrapper<Repeatability>()
                .eq(Repeatability::getColumnSn, columnSn)
                .eq(Repeatability::getType, type)
                .orderByDesc(Repeatability::getCreatedAt)
                .last("LIMIT 1"));
    }

}
