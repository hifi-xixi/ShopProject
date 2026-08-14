package com.ecommerce.exception;

/**
 * 业务异常
 *
 * <p>业务上"不该发生/不允许发生"的情况，统一抛这个异常。
 * 由 {@link GlobalExceptionHandler} 捕获，返回 HTTP 400 + {"message": "..."}，
 * 前端从 error.response.data.message 里取出提示文案。</p>
 */
public class BusinessException extends RuntimeException {

    public BusinessException(String message) {
        super(message);
    }
}
