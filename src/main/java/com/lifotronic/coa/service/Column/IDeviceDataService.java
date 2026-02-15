package com.lifotronic.coa.service.Column;


public interface IDeviceDataService {

    /**
     * 处理设备数据（通用）
     */
    void processDeviceData(String dataJson, String topicName);

    /**
     * 验证设备数据完整性
     */
    boolean validateDeviceData(String dataJson, String topicName);

    /**
     * 保存设备信息
     */
    void saveDeviceData(String sn, String model);

}