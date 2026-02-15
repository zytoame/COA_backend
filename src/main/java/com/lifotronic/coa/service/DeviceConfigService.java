package com.lifotronic.coa.service;

import com.lifotronic.coa.annotation.LogRecord;
import com.lifotronic.coa.common.exception.BadRequestException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lifotronic.coa.config.machine.model.ConnectionMode;
import com.lifotronic.coa.config.machine.model.DeviceMachineConfig;
import com.lifotronic.coa.entity.MachineConfigEntity;
import com.lifotronic.coa.mapper.machineConfig.MachineConfigMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class DeviceConfigService {

    private final MachineConfigMapper machineConfigMapper;

    public List<DeviceMachineConfig> listMachines() {
        List<MachineConfigEntity> entities = machineConfigMapper.selectList(
                new LambdaQueryWrapper<MachineConfigEntity>()
                        .orderByAsc(MachineConfigEntity::getName)
                        .orderByAsc(MachineConfigEntity::getId)
        );
        return entities.stream().map(this::toModel).toList();
    }

    public DeviceMachineConfig getMachineOrThrow(Long id) {
        if (id == null) {
            throw new BadRequestException("机器id不能为空");
        }
        MachineConfigEntity entity = machineConfigMapper.selectById(id);
        if (entity == null) {
            throw new BadRequestException("机器不存在: " + id);
        }
        return toModel(entity);
    }

    @LogRecord(
        success = "成功创建设备机器配置: {#result.name} (ID: {#result.id})",
        type = "设备管理",
        module = "创建机器配置"
    )
    public DeviceMachineConfig createMachine(DeviceMachineConfig input) {
        validateMachineInput(input, false);

        MachineConfigEntity entity = new MachineConfigEntity();
        entity.setName(input.getName());
        entity.setHost(input.getHost());
        entity.setPort(input.getPort());
        entity.setMode(input.getMode() == null ? null : input.getMode().name());

        machineConfigMapper.insert(entity);
        return toModel(entity);
    }

    @LogRecord(
        success = "成功更新设备机器配置: {#result.name} (ID: {#result.id})",
        fail = "更新设备机器配置失败: ID={#id}, err={#errorMsg}",
        type = "设备管理",
        module = "更新机器配置"
    )
    public DeviceMachineConfig updateMachine(Long id, DeviceMachineConfig input) {
        validateMachineInput(input, true);

        if (id == null) {
            throw new BadRequestException("机器id不能为空");
        }

        MachineConfigEntity existing = machineConfigMapper.selectById(id);
        if (existing == null) {
            throw new BadRequestException("机器不存在: " + id);
        }

        MachineConfigEntity update = new MachineConfigEntity();
        update.setId(id);
        update.setName(input.getName());
        update.setHost(input.getHost());
        update.setPort(input.getPort());
        update.setMode(input.getMode() == null ? null : input.getMode().name());
        machineConfigMapper.updateById(update);

        return getMachineOrThrow(id);
    }

    @LogRecord(
        success = "成功删除设备机器配置: ID={#id}",
        fail = "删除设备机器配置失败: ID={#id}, err={#errorMsg}",
        type = "设备管理",
        module = "删除机器配置"
    )
    public void deleteMachine(Long id) {
        if (id == null) {
            throw new BadRequestException("机器id不能为空");
        }
        int rows = machineConfigMapper.deleteById(id);
        if (rows <= 0) {
            throw new BadRequestException("机器不存在: " + id);
        }
    }

    private void validateMachineInput(DeviceMachineConfig input, boolean requireIdKnown) {
        if (input == null) {
            throw new BadRequestException("请求体不能为空");
        }
        if (!StringUtils.hasText(input.getName())) {
            throw new BadRequestException("机器名称不能为空");
        }
        if (!StringUtils.hasText(input.getHost())) {
            throw new BadRequestException("IP/Host不能为空");
        }
        if (input.getPort() == null || input.getPort() <= 0 || input.getPort() > 65535) {
            throw new BadRequestException("端口不合法");
        }
        if (input.getMode() == null) {
            throw new BadRequestException("连接模式不能为空");
        }
        if (requireIdKnown) {
            // update时id走path参数，不从body读取
        }
    }

    private DeviceMachineConfig toModel(MachineConfigEntity entity) {
        if (entity == null) {
            return null;
        }
        DeviceMachineConfig m = new DeviceMachineConfig();
        m.setId(entity.getId());
        m.setName(entity.getName());
        m.setHost(entity.getHost());
        m.setPort(entity.getPort());
        if (StringUtils.hasText(entity.getMode())) {
            m.setMode(Enum.valueOf(ConnectionMode.class, entity.getMode()));
        }
        return m;
    }
}
