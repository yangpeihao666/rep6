package com.sky.mes.config;

import com.sky.mes.common.BizException;
import com.sky.mes.common.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;


/**
 * 全局异常处理：业务异常/校验异常转 Result.error（HTTP 200，code=0），
 * 未知异常记日志后给模糊提示，不把 SQL/堆栈泄给前端。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BizException.class)
    public Result<Void> handleBiz(BizException e) {
        return Result.error(e.getMessage());
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, BindException.class,
            IllegalArgumentException.class})
    public Result<Void> handleValidation(Exception e) {
        String msg = e.getMessage();
        if (e instanceof MethodArgumentNotValidException) {
            msg = ((MethodArgumentNotValidException) e).getBindingResult()
                    .getFieldErrors().stream()
                    .map(f -> f.getField() + " " + f.getDefaultMessage())
                    .findFirst().orElse("参数校验失败");
        }
        return Result.error(msg);
    }

    @ExceptionHandler(DuplicateKeyException.class)
    public Result<Void> handleDuplicate(DuplicateKeyException e) {
        // 编码/单号唯一约束冲突是常见业务错误，给可读提示而非 ORA-00001
        return Result.error("数据已存在（编码或单号重复），请检查后重试");
    }

    @ExceptionHandler(Exception.class)
    public Result<Void> handleUnknown(Exception e) {
        log.error("未处理异常", e);
        return Result.error("系统繁忙，请稍后重试");
    }
}
