package com.momentseoul.momentseoul.global.error;

import com.momentseoul.momentseoul.global.response.ApiResponse;
import com.momentseoul.momentseoul.image.exception.ImageError;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@Slf4j
@RestControllerAdvice
public class ApiControllerAdvice extends ResponseEntityExceptionHandler {

    @ExceptionHandler(CoreException.class)
    public ResponseEntity<ApiResponse<Object>> handleBusinessException(CoreException e) {
        if (e.getErrorCode().getStatus().is5xxServerError()) {
            log.error("BusinessException : {}", e.getMessage(), e);
        } else {
            log.info("BusinessException : {} {}", e.getErrorCode().getCode(), e.getMessage());
        }
        return new ResponseEntity<>(ApiResponse.error(e.getErrorCode(), e.getData()), e.getErrorCode().getStatus());
    }

    @ExceptionHandler(AccessDeniedException.class)
    public void handleAccessDeniedException(AccessDeniedException e) {
        throw e;
    }

    @ExceptionHandler(AuthenticationException.class)
    public void handleAuthenticationException(AuthenticationException e) {
        throw e;
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Object>> handleException(Exception e) {
        log.error("Exception : {}", e.getMessage(), e);
        return new ResponseEntity<>(ApiResponse.error(CommonError.INTERNAL_ERROR), CommonError.INTERNAL_ERROR.getStatus());
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        Map<String, String> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(
                        fieldError -> fieldError.getField(),
                        fieldError -> fieldError.getDefaultMessage() != null ? fieldError.getDefaultMessage() : "",
                        (existing, replacement) -> replacement,
                        LinkedHashMap::new
                ));
        return handleExceptionInternal(ex, fieldErrors, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleMaxUploadSizeExceededException(
            MaxUploadSizeExceededException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        log.info("MaxUploadSizeExceededException : {}", ex.getMessage());
        return new ResponseEntity<>(
                ApiResponse.error(ImageError.FILE_SIZE_EXCEEDED),
                headers,
                ImageError.FILE_SIZE_EXCEEDED.getStatus()
        );
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex,
            Object body,
            HttpHeaders headers,
            HttpStatusCode statusCode,
            WebRequest request
    ) {
        ErrorCode errorCode = statusCode.is5xxServerError() ? CommonError.INTERNAL_ERROR : CommonError.INVALID_REQUEST;
        if (statusCode.is5xxServerError()) {
            log.error("Exception : {}", ex.getMessage(), ex);
        } else {
            log.info("Exception : {}", ex.getMessage());
        }
        Object errorData = (ex instanceof MethodArgumentNotValidException) ? body : null;
        return new ResponseEntity<>(ApiResponse.error(errorCode, errorData), headers, statusCode);
    }
}
