package com.lifotronic.coa.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.lifotronic.coa.entity.Column.Device;

import java.util.List;

public interface IDeviceService extends IService<Device> {
    List<Device> listAllDevices();
}
