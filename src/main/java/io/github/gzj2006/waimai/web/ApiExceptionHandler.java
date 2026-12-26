package io.github.gzj2006.waimai.web;

import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiError> handleApiException(ApiException exception) {
        String requestId = UUID.randomUUID().toString();
        ApiError error = new ApiError(exception.code(), exception.getMessage(), requestId);
        return ResponseEntity.status(exception.status()).header("X-Request-Id", requestId).body(error);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleInvalidType(MethodArgumentTypeMismatchException exception) {
        return handleApiException(ApiException.badRequest("参数 " + exception.getName() + " 格式不正确"));
    }

    public record ApiError(String code, String message, String requestId) {}
}
