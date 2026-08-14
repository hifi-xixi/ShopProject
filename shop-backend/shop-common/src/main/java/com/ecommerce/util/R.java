package com.ecommerce.util;

/**
 * 统一响应体（对应文档「统一响应结构设计」）
 *
 * <p>无论前端要对象、集合还是字符串，结果都是同一个信封：</p>
 * <pre>
 * {
 *   "code": 200,              // 200 成功；400 业务失败；401 未认证；500 服务器错误
 *   "msg":  "ok",             // 失败时是给用户看的提示，成功不需要
 *   "data": { ... }           // 成功时承载业务数据
 * }
 * </pre>
 *
 * <p>接口约定：成功返回 HTTP 200 + code=200；业务失败返回 HTTP 400 + code=400（msg 为原因）。
 * 前端按 code 判断业务成败，HTTP 401 由网关拦截并触发 refresh。</p>
 *
 * @param <T> data 的类型
 */
public class R<T> {

    /** 业务码：200 成功，400 业务失败，401 未认证，500 服务器错误 */
    private int code;

    /** 提示信息：失败时是给用户看的原因 */
    private String msg;

    /** 业务数据：成功时承载 */
    private T data;

    public R() {
    }

    public R(int code, String msg, T data) {
        this.code = code;
        this.msg = msg;
        this.data = data;
    }

    public static <T> R<T> success(T data) {
        return new R<>(200, "ok", data);
    }

    public static <T> R<T> success() {
        return success(null);
    }

    public static <T> R<T> error(String msg) {
        return error(400, msg);
    }

    public static <T> R<T> error(int code, String msg) {
        return new R<>(code, msg, null);
    }

    public int getCode() {
        return code;
    }

    public void setCode(int code) {
        this.code = code;
    }

    public String getMsg() {
        return msg;
    }

    public void setMsg(String msg) {
        this.msg = msg;
    }

    public T getData() {
        return data;
    }

    public void setData(T data) {
        this.data = data;
    }
}
