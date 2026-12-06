package com.ecommerce.payment.presentation.exception;
import com.ecommerce.payment.domain.exception.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import java.net.URI;
import lombok.extern.slf4j.Slf4j;
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {
    @ExceptionHandler(PaymentNotFoundException.class) ProblemDetail notFound(RuntimeException e,HttpServletRequest r){return problem(HttpStatus.NOT_FOUND,"Payment not found",e.getMessage(),r);}
    @ExceptionHandler({InvalidPaymentStateException.class, com.ecommerce.messaging.idempotency.IdempotencyConflictException.class}) ProblemDetail conflict(RuntimeException e,HttpServletRequest r){return problem(HttpStatus.CONFLICT,"Invalid payment state",e.getMessage(),r);}
    @ExceptionHandler({DomainValidationException.class,HttpMessageNotReadableException.class}) ProblemDetail bad(Exception e,HttpServletRequest r){return problem(HttpStatus.BAD_REQUEST,"Invalid request",e.getMessage(),r);}
    @ExceptionHandler(MethodArgumentNotValidException.class) ProblemDetail validation(MethodArgumentNotValidException e,HttpServletRequest r){var d=e.getBindingResult().getFieldErrors().stream().map(x->x.getField()+": "+x.getDefaultMessage()).sorted().findFirst().orElse("Request validation failed");return problem(HttpStatus.BAD_REQUEST,"Validation failed",d,r);}
    @ExceptionHandler(Exception.class) ProblemDetail internal(Exception e,HttpServletRequest r){log.error("Unhandled payment-service error at {}",r.getRequestURI(),e);return problem(HttpStatus.INTERNAL_SERVER_ERROR,"Internal server error","An unexpected error occurred",r);}
    private ProblemDetail problem(HttpStatus s,String t,String d,HttpServletRequest r){var p=ProblemDetail.forStatusAndDetail(s,d);p.setTitle(t);p.setInstance(URI.create(r.getRequestURI()));return p;}
}
