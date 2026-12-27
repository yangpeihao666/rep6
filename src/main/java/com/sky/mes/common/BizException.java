package com.sky.mes.common;

/**
 * 业务异常：状态机非法流转、库存不足、重复审批等都抛它，
 * 由全局处理器转成 Result.error，避免把堆栈/ SQL 细节泄给前端。
 */
public class BizException extends RuntimeException {
    public BizException(String message) {
        super(message);
    }
}
