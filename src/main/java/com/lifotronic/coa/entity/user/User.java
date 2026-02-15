package com.lifotronic.coa.entity.user;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.util.Date;

/**
 * 用户实体类
 * 用户角色：ADMIN（管理员）、CUSTOMER（客户）
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("user")
public class User implements Serializable {
    
    /**
     * 主键ID
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 企业微信用户ID，唯一标识，用于登录
     */
    @TableField(value = "userid")
    private String userid;

    /**
     * 用户名
     */
    @TableField(value = "username")
    private String username;

    /**
     * 用户角色：ADMIN-管理员, CUSTOMER-客户
     */
    @TableField(value = "role")
    private String role;


    /**
     * 头像URL
     */
    @TableField(value = "avatar")
    private String avatar;


    /**
     * 创建时间
     */
    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private Date createdAt;

    /**
     * 更新时间
     */
    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private Date updatedAt;


    /**
     * 用户角色枚举
     */
    public enum Role {
        /**
         * 管理员
         */
        ADMIN("ADMIN", "管理员"),
        
        /**
         * 客户
         */
        CUSTOMER("CUSTOMER", "客户");

        private final String code;
        private final String desc;

        Role(String code, String desc) {
            this.code = code;
            this.desc = desc;
        }

        public String getCode() {
            return code;
        }

        public String getDesc() {
            return desc;
        }

        /**
         * 根据code获取角色
         */
        public static Role fromCode(String code) {
            for (Role role : values()) {
                if (role.code.equals(code)) {
                    return role;
                }
            }
            return CUSTOMER; // 默认返回客户
        }
    }

    /**
     * 判断是否为管理员
     */
    public boolean isAdmin() {
        return Role.ADMIN.getCode().equals(this.role);
    }

    /**
     * 判断是否为客户
     */
    public boolean isCustomer() {
        return Role.CUSTOMER.getCode().equals(this.role);
    }

}
