package com.lifotronic.coa.annotation;

import java.lang.annotation.*;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface LogRecord {

    // 操作成功时的模版
    String success();

    // 操作失败时的模版
    String fail() default "";

    // 操作类型
    String type();

    // 操作模块
    String module();

    // 业务识别
    String bizNo() default "";

    // 业务类型
    String bizType() default "";

    // 操作人
    String operator() default "";

    // 条件表达式（SpEL），为true时才记录日志
    String condition() default "";

    // 是否异步记录（默认异步）
    boolean async() default true;

    // 是否记录方法参数
    boolean recordParams() default true;

    // 是否记录返回结果
    boolean recordResult() default false;
}
