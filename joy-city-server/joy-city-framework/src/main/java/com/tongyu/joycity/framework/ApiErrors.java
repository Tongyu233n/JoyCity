package com.tongyu.joycity.framework;

import com.tongyu.joycity.common.*;
import java.util.UUID;
import org.slf4j.LoggerFactory;
import org.springframework.dao.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.ErrorResponse;

@RestControllerAdvice
class ApiErrors {
    record Failure(int code, String message, String traceId) {}

    @ExceptionHandler(Exception.class)
    ResponseEntity<Failure> handle(Exception ex) {
        String trace = UUID.randomUUID().toString();
        ErrorCode error = ErrorCode.INTERNAL;
        if (ex instanceof BusinessException b) error = b.error;
        else if (ex instanceof org.springframework.web.multipart.MaxUploadSizeExceededException)
            return ResponseEntity.status(413).body(new Failure(413,"图片过大，最大支持 5 MB",trace));
        else if (ex instanceof DuplicateKeyException) error = ErrorCode.CONFLICT;
        else if (ex instanceof DataAccessResourceFailureException) error = ErrorCode.UNAVAILABLE;
        else if (ex instanceof ErrorResponse e && e.getStatusCode().is4xxClientError()) {
            int status = e.getStatusCode().value();
            return ResponseEntity.status(status).body(new Failure(status,
                    status == 404 ? "资源不存在" : "请求参数或方法错误", trace));
        } else if (ex instanceof org.springframework.beans.TypeMismatchException
                || ex instanceof org.springframework.http.converter.HttpMessageNotReadableException)
            error = ErrorCode.INVALID;
        if (error.status >= 500)
            LoggerFactory.getLogger(ApiErrors.class).error("traceId={} type={}", trace, ex.getClass().getName());
        String message = ex instanceof BusinessException ? ex.getMessage() : error.message;
        return ResponseEntity.status(error.status).body(new Failure(error.status, message, trace));
    }
}