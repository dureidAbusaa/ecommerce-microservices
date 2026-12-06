package com.ecommerce.inventory.presentation.exception;

import com.ecommerce.inventory.domain.exception.*;
import jakarta.servlet.http.HttpServletRequest;
import com.ecommerce.messaging.idempotency.IdempotencyConflictException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import java.net.URI;
import lombok.extern.slf4j.Slf4j;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {
    @ExceptionHandler({InventoryNotFoundException.class, ReservationNotFoundException.class})
    ProblemDetail notFound(RuntimeException ex, HttpServletRequest request) { return problem(HttpStatus.NOT_FOUND, "Resource not found", ex.getMessage(), request); }
    @ExceptionHandler({InsufficientStockException.class, ReservationRejectedException.class, IdempotencyConflictException.class, InvalidReservationStateException.class,
            ObjectOptimisticLockingFailureException.class, DataIntegrityViolationException.class})
    ProblemDetail conflict(RuntimeException ex, HttpServletRequest request) {
        String detail = ex instanceof DataIntegrityViolationException ? "Inventory already exists or violates a database constraint" : ex.getMessage();
        return problem(HttpStatus.CONFLICT, "Inventory conflict", detail, request);
    }
    @ExceptionHandler({DomainValidationException.class, HttpMessageNotReadableException.class})
    ProblemDetail badRequest(Exception ex, HttpServletRequest request) { return problem(HttpStatus.BAD_REQUEST, "Invalid request", ex.getMessage(), request); }
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        var detail = ex.getBindingResult().getFieldErrors().stream().map(e -> e.getField() + ": " + e.getDefaultMessage()).sorted().findFirst().orElse("Request validation failed");
        return problem(HttpStatus.BAD_REQUEST, "Validation failed", detail, request);
    }
    @ExceptionHandler(Exception.class)
    ProblemDetail internal(Exception ex, HttpServletRequest request) {
        log.error("Unhandled inventory-service error at {}", request.getRequestURI(), ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error", "An unexpected error occurred", request);
    }
    private ProblemDetail problem(HttpStatus status, String title, String detail, HttpServletRequest request) {
        var value = ProblemDetail.forStatusAndDetail(status, detail); value.setTitle(title); value.setInstance(URI.create(request.getRequestURI())); return value;
    }
}
