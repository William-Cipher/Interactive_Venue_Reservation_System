package com.civrs.common.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.civrs.common.exception.FieldErrorItem;
import java.util.List;
import org.slf4j.MDC;

public class ApiResponse<T> {
    private String code;
    private String message;
    private T data;
    private String traceId;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private List<FieldErrorItem> fieldErrors;

    public ApiResponse(String code, String message, T data, String traceId, List<FieldErrorItem> fieldErrors) {
        this.code = code; this.message = message; this.data = data; this.traceId = traceId; this.fieldErrors = fieldErrors;
    }
    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>("OK", "success", data, MDC.get("traceId"), null);
    }
    public static <T> ApiResponse<T> error(String code, String message, List<FieldErrorItem> errors) {
        return new ApiResponse<>(code, message, null, MDC.get("traceId"), errors);
    }
    public String getCode() { return code; }
    public String getMessage() { return message; }
    public T getData() { return data; }
    public String getTraceId() { return traceId; }
    public List<FieldErrorItem> getFieldErrors() { return fieldErrors; }
}
