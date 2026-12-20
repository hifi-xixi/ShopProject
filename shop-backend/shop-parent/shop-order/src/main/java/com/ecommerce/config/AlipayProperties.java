package com.ecommerce.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;


@ConfigurationProperties(prefix = "alipay")
public class AlipayProperties {

    /** 网关地址：沙箱 openapi-sandbox.dl.alipaydev.com，生产 openapi.alipay.com */
    private String gateway;

    /** 应用 APPID（沙箱应用的 APPID） */
    private String appId;

    /** 应用私钥（RSA2，PKCS8 格式，无 BEGIN/END 头尾） */
    private String privateKey;

    /** 支付宝公钥（不是应用公钥） */
    private String alipayPublicKey;

    /** 签名算法：RSA2 */
    private String signType = "RSA2";

    /** 字符集 */
    private String charset = "utf-8";

    /** 异步通知地址（支付宝服务器回调） */
    private String notifyUrl;

    /** 同步回跳地址（支付完成跳回后端，再重定向前端） */
    private String returnUrl;

    /** return 接口验签后重定向的前端地址 */
    private String frontReturnUrl;

    /**
     * 是否配置了可用的支付宝参数。
     * 未配置时订单服务仍可启动，但支付相关操作会返回明确的业务错误。
     */
    public boolean isConfigured() {
        return hasText(gateway) && hasText(appId) && hasText(privateKey) && hasText(alipayPublicKey);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    public String getGateway() {
        return gateway;
    }

    public void setGateway(String gateway) {
        this.gateway = gateway;
    }

    public String getAppId() {
        return appId;
    }

    public void setAppId(String appId) {
        this.appId = appId;
    }

    public String getPrivateKey() {
        return privateKey;
    }

    public void setPrivateKey(String privateKey) {
        this.privateKey = privateKey;
    }

    public String getAlipayPublicKey() {
        return alipayPublicKey;
    }

    public void setAlipayPublicKey(String alipayPublicKey) {
        this.alipayPublicKey = alipayPublicKey;
    }

    public String getSignType() {
        return signType;
    }

    public void setSignType(String signType) {
        this.signType = signType;
    }

    public String getCharset() {
        return charset;
    }

    public void setCharset(String charset) {
        this.charset = charset;
    }

    public String getNotifyUrl() {
        return notifyUrl;
    }

    public void setNotifyUrl(String notifyUrl) {
        this.notifyUrl = notifyUrl;
    }

    public String getReturnUrl() {
        return returnUrl;
    }

    public void setReturnUrl(String returnUrl) {
        this.returnUrl = returnUrl;
    }

    public String getFrontReturnUrl() {
        return frontReturnUrl;
    }

    public void setFrontReturnUrl(String frontReturnUrl) {
        this.frontReturnUrl = frontReturnUrl;
    }
}
