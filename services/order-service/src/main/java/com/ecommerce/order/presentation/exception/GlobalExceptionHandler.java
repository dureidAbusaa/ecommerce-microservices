package com.ecommerce.order.presentation.exception;

import com.ecommerce.order.domain.exception.DomainValidationException;
import com.ecommerce.order.domain.exception.InvalidOrderStateException;
import com.ecommerce.order.domain.exception.OrderNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import lombok.extern.slf4j.Slf4j;

import java.net.URI;
import com.ecommerce.order.application.exception.*;
import java.util.UUID;
import org.springframework.web.servlet.NoHandlerFoundException;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {
    @ExceptionHandler(OrderNotFoundException.class)
    ProblemDetail notFound(OrderNotFoundException ex, HttpServletRequest request) {
        return problem(HttpStatus.NOT_FOUND, "Order not found", ex.getMessage(), request);
    }

    @ExceptionHandler(NoHandlerFoundException.class)
    ProblemDetail routeNotFound(NoHandlerFoundException ex, HttpServletRequest request) {
        return problem(HttpStatus.NOT_FOUND, "Endpoint not found", "No endpoint is available for this request", request);
    }

    @ExceptionHandler(InvalidOrderStateException.class)
    ProblemDetail conflict(InvalidOrderStateException ex, HttpServletRequest request) {
        return problem(HttpStatus.CONFLICT, "Invalid order state", ex.getMessage(), request);
    }

    @ExceptionHandler({OrderProcessingRejectedException.class, PaymentRejectedException.class})
    ProblemDetail rejected(RuntimeException ex, HttpServletRequest request) {
        UUID orderId = ex instanceof OrderProcessingRejectedException value ? value.getOrderId()
                : ((PaymentRejectedException) ex).getOrderId();
        return workflowProblem(HttpStatus.CONFLICT, "Order processing rejected", ex.getMessage(), orderId, request);
    }

    @ExceptionHandler(com.ecommerce.messaging.idempotency.IdempotencyConflictException.class)
    ProblemDetail idempotencyConflict(RuntimeException ex, HttpServletRequest request) {
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, "Idempotency key reuse", ex.getMessage(), request);
    }

    @ExceptionHandler(CompensationFailedException.class)
    ProblemDetail compensation(CompensationFailedException ex, HttpServletRequest request) {
        return workflowProblem(HttpStatus.BAD_GATEWAY, "Compensation failed", ex.getMessage(), ex.getOrderId(), request);
    }

    @ExceptionHandler(IncompleteWorkflowException.class)
    ProblemDetail incomplete(IncompleteWorkflowException ex, HttpServletRequest request) {
        HttpStatus status = ex.getCause() instanceof RemoteOperationTimeoutException ? HttpStatus.GATEWAY_TIMEOUT
                : ex.getCause() instanceof RemoteServiceUnavailableException ? HttpStatus.SERVICE_UNAVAILABLE
                : HttpStatus.BAD_GATEWAY;
        return workflowProblem(status, "Order processing incomplete", ex.getMessage(), ex.getOrderId(), request);
    }

    @ExceptionHandler({DomainValidationException.class, HttpMessageNotReadableException.class})
    ProblemDetail badRequest(Exception ex, HttpServletRequest request) {
        return problem(HttpStatus.BAD_REQUEST, "Invalid request", ex.getMessage(), request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        var detail = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .sorted().findFirst().orElse("Request validation failed");
        return problem(HttpStatus.BAD_REQUEST, "Validation failed", detail, request);
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail internal(Exception ex, HttpServletRequest request) {
        log.error("Unhandled order-service error at {}", request.getRequestURI(), ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error", "An unexpected error occurred", request);
    }

    private ProblemDetail problem(HttpStatus status, String title, String detail, HttpServletRequest request) {
        var problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setInstance(URI.create(request.getRequestURI()));
        return problem;
    }

    private ProblemDetail workflowProblem(HttpStatus status, String title, String detail, UUID orderId,
                                          HttpServletRequest request) {
        var problem = problem(status, title, detail, request);
        problem.setProperty("orderId", orderId);
        return problem;
    }
}
