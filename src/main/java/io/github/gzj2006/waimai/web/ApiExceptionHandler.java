package io.github.gzj2006.waimai.web;

import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(org.springframework.web.bind.MissingServletRequestParameterException.class)
    public ResponseEntity<ApiError> handleMissingParameter(org.springframework.web.bind.MissingServletRequestParameterException error) {
        return handleApiException(ApiException.badRequest("缺少参数 " + error.getParameterName()));
    }
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiError> handleApiException(ApiException exception) {
        String requestId = UUID.randomUUID().toString();
        ApiError error = new ApiError(exception.code(), exception.getMessage(), requestId);
        var response = ResponseEntity.status(exception.status()).cacheControl(CacheControl.noStore())
                .header("X-Request-Id", requestId);
        if (exception.status() == HttpStatus.UNAUTHORIZED) {
            response.header(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        }
        return response.body(error);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleInvalidType(MethodArgumentTypeMismatchException exception) {
        return handleApiException(ApiException.badRequest("参数 " + exception.getName() + " 格式不正确"));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleInvalidBody() {
        return handleApiException(ApiException.badRequest("请求数据格式不正确"));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleInvalidFields(MethodArgumentNotValidException exception) {
        var fieldError = exception.getBindingResult().getFieldError();
        return handleApiException(ApiException.badRequest(
                fieldError == null ? "请检查输入内容" : fieldError.getDefaultMessage()));
    }

    public record ApiError(String code, String message, String requestId) {}
}
