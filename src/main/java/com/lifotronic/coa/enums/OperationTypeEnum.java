package com.lifotronic.coa.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@Getter
public enum OperationTypeEnum {
    // 基础操作
    CREATE("create", "新增"),
    UPDATE("update", "修改"),
    DELETE("delete", "删除"),
    QUERY("query", "查询"),
    EXPORT("export", "导出"),
    IMPORT("import", "导入"),


    // 报告相关
    APPROVE("approve", "合格报告审核"),
    BATCH_APPROVE("batch_approve", "合格报告批量审核"),
    DOWNLOAD("download", "下载报告"),
    PREVIEW("preview", "预览"),
    REPORT_DELETE("report_delete", "删除报告"),
    REPORT_ARCHIVE("report_archive", "归档报告"),
    REPORT_BATCH_DOWNLOAD("report_batch_download", "批量下载报告"),

    // 系统相关
    USER_LOGIN("user_login", "用户登录"),
    USER_LOGOUT("user_logout", "用户登出"),
    PASSWORD_CHANGE("password_change", "修改密码");

    @EnumValue
    private final String code;
    @JsonValue
    private final String name;

    OperationTypeEnum(String code, String name) {
        this.code = code;
        this.name = name;
    }
    /**
     * 通过code获取枚举
     */
    public static OperationTypeEnum fromCode(String code) {
        if (code == null) {
            return null;
        }
        for (OperationTypeEnum e : values()) {
            if (e.code.equals(code)) {
                return e;
            }
        }
        return null;
    }

    /**
     * 通过name获取枚举
     */
    public static OperationTypeEnum fromName(String name) {
        if (name == null) {
            return null;
        }
        for (OperationTypeEnum e : values()) {
            if (e.name.equals(name)) {
                return e;
            }
        }
        return null;
    }

    /**
     * 获取所有操作类型的code列表
     */
    public static List<String> getAllCodes() {
        return Arrays.stream(values())
                .map(OperationTypeEnum::getCode)
                .collect(Collectors.toList());
    }

    /**
     * 获取所有操作类型的name列表
     */
    public static List<String> getAllNames() {
        return Arrays.stream(values())
                .map(OperationTypeEnum::getName)
                .collect(Collectors.toList());
    }
}
