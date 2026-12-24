package com.civrs.common.exception;

import com.civrs.common.api.ApiResponse;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BindException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BizException.class)
    public ResponseEntity<ApiResponse<Object>> biz(BizException e) {
        HttpHeaders headers = new HttpHeaders();
        if ("LOGIN_RATE_LIMITED".equals(e.getCode())) headers.set("Retry-After", "600");
        return ResponseEntity.status(e.getHttpStatus()).headers(headers)
                .body(ApiResponse.error(e.getCode(), e.getMessage(), e.getFieldErrors()));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, BindException.class})
    public ResponseEntity<ApiResponse<Object>> validation(BindException e) {
        List<FieldErrorItem> errors = e.getBindingResult().getFieldErrors().stream()
                .map(f -> new FieldErrorItem(f.getField(), f.getDefaultMessage() == null ? "参数不合法" : f.getDefaultMessage()))
                .toList();
        return ResponseEntity.badRequest().body(ApiResponse.error("VALIDATION_FAILED", "请求参数校验失败", errors));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Object>> constraint(ConstraintViolationException e) {
        return ResponseEntity.badRequest().body(ApiResponse.error("VALIDATION_FAILED", "参数不合法", null));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<Object>> notFound(NoResourceFoundException e) {
        return ResponseEntity.status(404).body(ApiResponse.error("RESOURCE_NOT_FOUND", "接口不存在", null));
    }

    @ExceptionHandler({MissingRequestHeaderException.class, MissingServletRequestPartException.class,
            MissingServletRequestParameterException.class, MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class, HttpMediaTypeNotSupportedException.class, IllegalArgumentException.class})
    public ResponseEntity<ApiResponse<Object>> badRequest(Exception e) {
        return ResponseEntity.badRequest().body(ApiResponse.error("BAD_REQUEST", "请求参数格式不正确", null));
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiResponse<Object>> auth(AuthenticationException e) {
        return ResponseEntity.status(401).body(ApiResponse.error("UNAUTHORIZED", "请先登录或登录已过期", null));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Object>> denied(AccessDeniedException e) {
        return ResponseEntity.status(403).body(ApiResponse.error("FORBIDDEN", "没有权限执行该操作", null));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Object>> uploadSize(MaxUploadSizeExceededException e) {
        return ResponseEntity.status(413).body(ApiResponse.error("FILE_TOO_LARGE", "图片大小不能超过 5MB", null));
    }

    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<ApiResponse<Object>> duplicate(DuplicateKeyException e) {
        return ResponseEntity.status(409).body(ApiResponse.error("RESOURCE_CONFLICT", "数据已存在或已被占用，请刷新后重试", null));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Object>> internal(Exception e) {
        log.error("Unhandled server error", e);
        return ResponseEntity.status(500).body(ApiResponse.error("INTERNAL_ERROR", "系统繁忙，请稍后重试", null));
    }
}
