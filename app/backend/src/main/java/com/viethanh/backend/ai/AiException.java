package com.viethanh.backend.ai;

import org.springframework.http.HttpStatus;

public class AiException extends RuntimeException {
    private final HttpStatus status;
    private final String code;
    private final boolean retryable;
    private final int retryAfterSeconds;

    public AiException(HttpStatus status, String code, String message, boolean retryable, int retryAfterSeconds) {
        super(message);
        this.status = status;
        this.code = code;
        this.retryable = retryable;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public HttpStatus status() { return status; }
    public String code() { return code; }
    public boolean retryable() { return retryable; }
    public int retryAfterSeconds() { return retryAfterSeconds; }

    public static AiException invalidResponse() {
        return new AiException(HttpStatus.BAD_GATEWAY, "AI_INVALID_RESPONSE",
                "Phản hồi AI chưa hợp lệ. Vui lòng thử lại.", true, 0);
    }
}
