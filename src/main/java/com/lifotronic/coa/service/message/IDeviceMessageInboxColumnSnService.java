package com.lifotronic.coa.service.message;

import java.util.Map;

public interface IDeviceMessageInboxColumnSnService {

    Map<String, Object> checkColumnSn(Long inboxId, String columnSn);
}
