package com.sky.mes.common;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 统一响应信封 {code,msg,data}。
 * 为什么与订货系统侧同构：前端/联调人员一套解析逻辑走天下，错误码语义一致。
 */
@Data
@AllArgsConstructor
public class Result<T> {
    private Integer code; // 1 成功，0 业务失败
    private String msg;
    private T data;

    public static <T> Result<T> success(T data) {
        return new Result<>(1, "success", data);
    }

    public static <T> Result<T> success() {
        return new Result<>(1, "success", null);
    }

    public static <T> Result<T> error(String msg) {
        return new Result<>(0, msg, null);
    }
}
