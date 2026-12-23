package com.civrs.common.exception;

import java.util.List;


public class BizException extends RuntimeException {
    private final int httpStatus;
    private final String code;
    private final List<FieldErrorItem> fieldErrors;

    public BizException(int httpStatus, String code, String message) { this(httpStatus, code, message, null); }
    public BizException(int httpStatus, String code, String message, List<FieldErrorItem> fieldErrors) {
        super(message); this.httpStatus = httpStatus; this.code = code; this.fieldErrors = fieldErrors;
    }
    public int getHttpStatus() { return httpStatus; }
    public String getCode() { return code; }
    public List<FieldErrorItem> getFieldErrors() { return fieldErrors; }
    public static BizException badRequest(String code, String message) { return new BizException(400, code, message); }
    public static BizException forbidden(String code, String message) { return new BizException(403, code, message); }
    public static BizException notFound(String code, String message) { return new BizException(404, code, message); }
    public static BizException conflict(String code, String message) { return new BizException(409, code, message); }
}

