package com.sky.mes.common;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 接口权限注解：标注在 Controller 方法上，拦截器按 Permissions 矩阵校验。
 * 为什么注解而非每个方法手写 if：权限声明与接口同处一地，漏写一眼可见，
 * 且前端菜单显隐用同一套权限码，前后端口径一致。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequirePermission {
    String value();
}
