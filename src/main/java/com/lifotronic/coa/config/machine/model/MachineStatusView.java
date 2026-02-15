package com.lifotronic.coa.config.machine.model;

import lombok.Data;

@Data
public class MachineStatusView {
    private Long id;
    private String name;
    private ConnectionMode mode;
    private String host;
    private Integer port;
    private Boolean active;
    private ConnectionStatus status;
}
