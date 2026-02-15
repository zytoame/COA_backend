package com.lifotronic.coa.config.machine.connection;

import com.lifotronic.coa.config.machine.model.ConnectionMode;
import com.lifotronic.coa.config.machine.model.ConnectionStatus;

public interface DeviceConnection {

    void connect();

    void disconnect();

    ConnectionStatus getStatus();

    ConnectionMode getMode();
}
