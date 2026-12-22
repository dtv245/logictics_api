package com.company.logicstic.exception;

import com.company.logicstic.dto.ApiError;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final List<ApiError> errors;
    private final Map<String, Object> params;

    public ApiException(HttpStatus status, String code, String message) {
        this(status, code, message, List.of(), Map.of());
    }

    public ApiException(HttpStatus status, String code, String message, Map<String, Object> params) {
        this(status, code, message, List.of(), params);
    }

    public ApiException(
            HttpStatus status, String code, String message, List<ApiError> errors, Map<String, Object> params) {
        super(message);
        this.status = status;
        this.code = code;
        this.errors = List.copyOf(errors);
        this.params = Map.copyOf(params);
    }

    public List<ApiError> getErrors() {
        return errors;
    }

    public Map<String, Object> getParams() {
        return params;
    }

    public HttpHeaders getHeaders() {
        return new HttpHeaders();
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
