package com.lifotronic.coa.service.message;

public interface IDeviceMessageReplayTxService {
    boolean replay(Long inboxId);
}
