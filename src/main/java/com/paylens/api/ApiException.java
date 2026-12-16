package com.paylens.api;

import java.util.Map;
import org.springframework.http.HttpStatus;

public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final Map<String, Object> details;

    public ApiException(HttpStatus status, String code) {
        this(status, code, Map.of());
    }

    /** details are added to the problem next to the code, such as the employees concerned. */
    public ApiException(HttpStatus status, String code, Map<String, Object> details) {
        super(code);
        this.status = status;
        this.details = Map.copyOf(details);
    }

    public HttpStatus status() {
        return status;
    }

    public Map<String, Object> details() {
        return details;
    }
}
