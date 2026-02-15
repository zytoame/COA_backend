package com.lifotronic.coa.service.report.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

import com.lifotronic.coa.annotation.LogRecord;
import com.lifotronic.coa.common.exception.BusinessException;
import com.lifotronic.coa.entity.Column.ChromatographyColumn;
import com.lifotronic.coa.entity.Column.Standard;

import com.lifotronic.coa.integration.sap.zsd071.Zsd071Client;
import com.lifotronic.coa.mapper.Column.ChromatographyColumnMapper;
import com.lifotronic.coa.mapper.Column.StandardMapper;
import com.lifotronic.coa.service.report.IStandardService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class StandardServiceImpl extends ServiceImpl<StandardMapper, Standard> implements IStandardService {
    private final ChromatographyColumnMapper chromatographyColumnMapper;
    private final StandardMapper standardMapper;
    private final Zsd071Client zsd071Client;

    /**
     * 标准/模板管理：按条件列出标准（条件都可选）
     * @return
     */
    @Override
    public List<Standard> listStandards(String columnPrefix, Integer seconds, Standard.StandardType standardType) {
        QueryWrapper<Standard> qw = new QueryWrapper<>();
        if (columnPrefix != null && !columnPrefix.isBlank()) {
            qw.eq("column_prefix", columnPrefix.trim());
        }
        if (standardType != null) {
            qw.eq("standard_type", standardType);
        }
        if (seconds != null) {
            qw.eq("seconds", seconds);
        }
        qw.orderByAsc("column_prefix").orderByAsc("standard_type").orderByAsc("seconds");
        return baseMapper.selectList(qw);
    }

    /**
     * 根据层析柱序列号获取标准配置
     * @param columnSn
     * @return
     */
    @Override
    public Standard getColumnStandard(String columnSn) {
        if (columnSn == null || columnSn.length() < 4) {
            throw new IllegalArgumentException("层析柱序列号不能为空且长度不能小于4");
        }
        // 层析柱序列号前四位
        String columnPrefix = columnSn.substring(0, 4);

        // 第1层：仅按前缀匹配。若唯一则直接返回。
        List<Standard> standardsByPrefix = baseMapper.selectList(
                new QueryWrapper<Standard>()
                        .eq("column_prefix", columnPrefix)
        );
        if (standardsByPrefix == null || standardsByPrefix.isEmpty()) {
            throw new BusinessException("未找到对应的层析柱标准配置，columnSn=" + columnSn);
        }
        if (standardsByPrefix.size() == 1) {
            return standardsByPrefix.get(0);
        }

        // 第2层：需要秒数（未来可改为从SAP查询得到；当前暂从chromatography_columns中取）
        ChromatographyColumn column = chromatographyColumnMapper.selectOne(
                new QueryWrapper<ChromatographyColumn>()
                        .eq("column_sn", columnSn)
                        .orderByDesc("updated_at")
                        .last("limit 1")
        );
        if (column == null) {
            throw new BusinessException("标准配置不唯一，且缺少层析柱信息无法继续筛选，columnSn=" + columnSn);
        }
        Integer seconds = column.getSeconds();
        if (seconds == null) {
            throw new BusinessException("标准配置不唯一，且层析柱秒数信息不存在无法继续筛选，columnSn=" + columnSn);
        }

        List<Standard> standardsBySeconds = baseMapper.selectList(
                new QueryWrapper<Standard>()
                        .eq("column_prefix", columnPrefix)
                        .eq("seconds", seconds)
        );
        if (standardsBySeconds == null || standardsBySeconds.isEmpty()) {
            throw new BusinessException("未找到对应的层析柱标准配置(按秒数筛选后为空)，columnSn=" + columnSn);
        }
        if (standardsBySeconds.size() == 1) {
            return standardsBySeconds.get(0);
        }

        // 第3层：需要标准版本（CN/EN）。注意：Standard.standardType是枚举。
        String standardTypeRaw = column.getStandardType();
        if (standardTypeRaw == null || standardTypeRaw.isBlank()) {
            // 从SAP获取标准版本信息（根据序列号获取）
            var result = zsd071Client.queryStandardTypeByGernr(columnSn);
            if (!result.isSuccess() || result.getData() == null || result.getData().isBlank()) {
                throw new BusinessException((result == null || result.getMessage() == null || result.getMessage().isBlank())
                        ? ("SAP 未查到该序列号的标准版本信息: " + columnSn)
                        : result.getMessage());
            }

            standardTypeRaw = result.getData().trim();
            column.setStandardType(standardTypeRaw);
            chromatographyColumnMapper.updateById(column);
        }
        // 解析枚举
        Standard.StandardType standardType;
        try {
            standardType = Standard.StandardType.valueOf(standardTypeRaw);
        } catch (Exception e) {
            throw new BusinessException("层析柱标准版本信息不合法，standardType=" + standardTypeRaw + ", columnSn=" + columnSn);
        }
        List<Standard> standardsByType = baseMapper.selectList(
                new QueryWrapper<Standard>()
                        .eq("column_prefix", columnPrefix)
                        .eq("seconds", seconds)
                        .eq("standard_type", standardType)
        );
        if (standardsByType == null || standardsByType.isEmpty()) {
            throw new BusinessException("未找到对应的层析柱标准配置(按版本筛选后为空)，columnSn=" + columnSn + "seconds=" + seconds + ", standardType=" + standardType);
        }
        if (standardsByType.size() == 1) {
            return standardsByType.get(0);
        }
        throw new BusinessException("层析柱标准配置不唯一，请检查standard表配置，columnSn=" + columnSn);
    }

    @LogRecord(
            module = "standard",
            type = "create",
            success = "新增层析柱标准{{#standard.getColumnPrefix()}}成功",
            fail = "新增层析柱标准{{#standard.getColumnPrefix()}}失败",
            bizNo = "{{#standard.getColumnPrefix()}}"
    )
    @Override
    public boolean addColumnStandard(Standard standard) {
        if(standard == null){
            throw new BusinessException("标准配置不能为空");
        }
        validateStandardForSave(standard);

        try {
            QueryWrapper<Standard> queryWrapper = new QueryWrapper<Standard>()
                    .eq("column_prefix", standard.getColumnPrefix())
                    .eq("standard_type", standard.getStandardType());

            if (standard.getSeconds() == null) {
                queryWrapper.isNull("seconds");
            } else {
                queryWrapper.eq("seconds", standard.getSeconds());
            }

            Long count = standardMapper.selectCount(queryWrapper);
            if(count > 0){
                throw new BusinessException("该层析柱标准配置已存在，无法重复添加");
            }
            return this.save(standard);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("新增层析柱标准配置失败，standard={}", standard, e);
            throw new BusinessException("新增层析柱标准配置失败",e);
        }
    }

    // 校验标准配置的必填字段
    private void validateStandardForSave(Standard standard) {
        if (standard.getColumnPrefix() == null || standard.getColumnPrefix().isBlank() || standard.getColumnPrefix().length() < 4) {
            throw new BusinessException("层析柱前缀不能为空且长度不能小于4");
        }
        if (standard.getStandardType() == null) {
            throw new BusinessException("标准版本不能为空");
        }
        requireNonNull(standard.getMinTemperature(), "最低温度");
        requireNonNull(standard.getMaxTemperature(), "最高温度");
        requireNonNull(standard.getMinPressure(), "最低压力");
        requireNonNull(standard.getMaxPressure(), "最高压力");
        requireNonNull(standard.getMinPeakTime(), "最小出峰时间");
        requireNonNull(standard.getMaxPeakTime(), "最大出峰时间");
        requireNonNull(standard.getMaxCv(), "最大CV");
        if (standard.getRepeatabilityTest() == null || standard.getRepeatabilityTest().isBlank()) {
            throw new BusinessException("重复性测试字段不能为空");
        }
        if (standard.getProductName() == null || standard.getProductName().isBlank()) {
            throw new BusinessException("产品名称不能为空");
        }
    }

    // 校验 字段 非空
    private void requireNonNull(BigDecimal v, String label) {
        if (v == null) {
            throw new BusinessException(label + "不能为空");
        }
    }

    @LogRecord(
            module = "standard",
            type = "update",
            success = "修改层析柱标准{{#standard.getColumnPrefix()}}成功",
            fail = "修改层析柱标准{{#standard.getColumnPrefix()}}失败",
            bizNo = "{{#standard.getColumnPrefix()}}"
    )
    @Override
    public boolean updateColumnStandard(Standard standard) {
        if(standard == null){
            throw new BusinessException("标准配置不能为空");
        }
        try {
            validateStandardForSave(standard);

            QueryWrapper<Standard> queryWrapper = new QueryWrapper<Standard>()
                    .eq("column_prefix", standard.getColumnPrefix())
                    .eq("standard_type", standard.getStandardType());

            // 标准的秒数可以为空
            if (standard.getSeconds() == null) {
                queryWrapper.isNull("seconds");
            } else {
                queryWrapper.eq("seconds", standard.getSeconds());
            }

            Standard existingStandard = standardMapper.selectOne(queryWrapper);

            if(existingStandard == null){
                throw new BusinessException("未找到要修改的标准配置");
            }
            standard.setId(existingStandard.getId());
            return this.updateById(standard);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("修改层析柱标准配置失败，standard={}", standard, e);
            throw new BusinessException("修改层析柱标准配置失败",e);
        }
    }


}
