package com.tongyu.joycity.common;

public enum ErrorCode {
    INVALID(400, "请求参数错误"), UNAUTHORIZED(401, "登录凭证无效或已过期"),
    FORBIDDEN(403, "账号已停用"), NOT_FOUND(404, "资源不存在"),
    CONFLICT(409, "记录已存在"), LIMITED(429, "操作频繁，请稍后再试"),
    INTERNAL(500, "服务内部错误"), UNAVAILABLE(503, "服务暂不可用");

    public final int status;
    public final String message;

    ErrorCode(int status, String message) {
        this.status = status;
        this.message = message;
    }
}