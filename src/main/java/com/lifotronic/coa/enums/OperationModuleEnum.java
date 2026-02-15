package com.lifotronic.coa.enums;

import lombok.Getter;

@Getter
public enum OperationModuleEnum {
    COLUMN_MANAGEMENT("column", "层析柱管理"),
    REPORT_MANAGEMENT("report", "报告管理"),
    STANDARD_MANAGEMENT("standard","标准管理"),
    USER_MANAGEMENT("user","用户管理"),
    SYSTEM_MANAGEMENT("system","系统管理");

    private final String code;
    private final String name;

    OperationModuleEnum(String code, String name) {
        this.code = code;
        this.name = name;
    }

    public static OperationModuleEnum fromCode(String code) {
        for (OperationModuleEnum e : values()) {
            if (e.code.equals(code)) {
                return e;
            }
        }
        return null;
    }
}
