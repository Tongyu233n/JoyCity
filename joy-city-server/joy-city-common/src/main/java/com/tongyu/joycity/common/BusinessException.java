package com.tongyu.joycity.common;

public class BusinessException extends RuntimeException {
    public final ErrorCode error;

    public BusinessException(ErrorCode error) {
        this(error, error.message);
    }

    public BusinessException(ErrorCode error, String message) {
        super(message);
        this.error = error;
    }
}