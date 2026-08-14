package com.ecommerce.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

/**
 * 全局异常处理器
 *
 * <p>统一接口异常返回格式，前端约定：失败时 HTTP 非 2xx，body 为 {"message": "具体原因"}。</p>
 *
 * <ul>
 *     <li>BusinessException  → 业务失败，HTTP 400（如：验证码错误、用户名已存在、原密码不正确）</li>
 *     <li>其它异常           → 服务器错误，HTTP 500（打印日志，方便排查；不把内部细节暴露给前端）</li>
 * </ul>
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * 业务异常：提示信息直接返回给前端，状态码 400（"请求没做对"）
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Map<String, Object>> handleBusiness(BusinessException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", e.getMessage()));
    }

    /**
     * 兜底异常：真正的服务器 bug，打印完整堆栈，前端只看到一句话，状态码 500
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleOther(Exception e) {
        log.error("服务器异常", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("message", "服务器开小差了，请稍后再试"));
    }
}
