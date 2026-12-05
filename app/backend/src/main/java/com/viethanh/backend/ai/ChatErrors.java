package com.viethanh.backend.ai;

import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = ChatController.class)
public class ChatErrors {
    public record Error(String code, String message, boolean retryable) {}

    @ExceptionHandler(AiException.class)
    public ResponseEntity<Error> ai(AiException exception) {
        var response = ResponseEntity.status(exception.status());
        if (exception.retryAfterSeconds() > 0) {
            response.header("Retry-After", Integer.toString(exception.retryAfterSeconds()));
        }
        return response.body(new Error(exception.code(), exception.getMessage(), exception.retryable()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Error> invalid(IllegalArgumentException exception) {
        return ResponseEntity.badRequest().body(new Error("INVALID_REQUEST", exception.getMessage(), false));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Error> unreadable() {
        return ResponseEntity.badRequest().body(new Error("INVALID_REQUEST", "Nội dung JSON chưa hợp lệ.", false));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Error> unexpected(Exception exception) {
        org.slf4j.LoggerFactory.getLogger(ChatErrors.class).error("Chat processing failed", exception);
        return ResponseEntity.internalServerError()
                .body(new Error("INTERNAL_ERROR", "Chưa thể xử lý tin nhắn. Vui lòng quay lại sau.", false));
    }
}
