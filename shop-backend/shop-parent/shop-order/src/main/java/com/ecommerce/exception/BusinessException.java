package com.ecommerce.exception;

/**
 * 业务异常
 *
 * <p>业务上"不该发生/不允许发生"的情况，统一抛这个异常。
 * 由 {@link GlobalExceptionHandler} 捕获，返回 HTTP 400 + R{code=400, msg=原因}。</p>
 */
public class BusinessException extends RuntimeException {

    public BusinessException(String message) {
        super(message);
    }
}
