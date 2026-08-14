package com.ecommerce.exception;

/**
 * 业务异常
 *
 * <p>业务上"不该发生/不允许发生"的情况，统一抛这个异常。
 * 由 {@link GlobalExceptionHandler} 捕获，返回 HTTP 400 + {"message": "..."}，
 * 前端从 error.response.data.message 里取出提示文案。
 * 这样业务错误不会被 Spring 默认当成 500，也能区分"请求参数/业务不满足"和"服务器真的出错了"。</p>
 */
public class BusinessException extends RuntimeException {

    public BusinessException(String message) {
        super(message);
    }
}
