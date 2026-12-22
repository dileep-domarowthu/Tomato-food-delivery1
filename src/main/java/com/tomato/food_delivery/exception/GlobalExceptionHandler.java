package com.tomato.food_delivery.exception;

import java.util.List;
import org.slf4j.*;
import org.springframework.dao.*;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiError> api(ApiException e) {
        return json(e.status, ApiError.of(e.code, e.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> invalid(MethodArgumentNotValidException e) {
        List<String> details = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + " " + f.getDefaultMessage()).toList();
        return json(HttpStatus.BAD_REQUEST, ApiError.of("VALIDATION_FAILED", "Request validation failed", details));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiError> unreadable(Exception e) {
        return json(HttpStatus.BAD_REQUEST, ApiError.of("BAD_REQUEST", "Malformed request"));
    }

    /** Lost a race that a database constraint or lock caught. */
    @ExceptionHandler({DataIntegrityViolationException.class, ConcurrencyFailureException.class})
    public ResponseEntity<ApiError> race(Exception e) {
        log.warn("Conflicting write rejected: {}", e.getMessage());
        return json(HttpStatus.CONFLICT, ApiError.of("CONFLICT", "Conflicting update, please retry"));
    }

    /** The SSE client went away; there is nobody to answer. */
    @ExceptionHandler(org.springframework.web.context.request.async.AsyncRequestNotUsableException.class)
    public void clientGone() {
        log.debug("Client disconnected");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> other(Exception e) {
        if (e instanceof ErrorResponse er) {
            HttpStatusCode s = er.getStatusCode();
            return json(s, ApiError.of("REQUEST_ERROR", er.getBody().getDetail()));
        }
        log.error("Unhandled error", e);
        return json(HttpStatus.INTERNAL_SERVER_ERROR, ApiError.of("INTERNAL_ERROR", "Unexpected error"));
    }

    private ResponseEntity<ApiError> json(HttpStatusCode status, ApiError body) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(body);
    }
}
