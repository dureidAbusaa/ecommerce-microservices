package com.ecommerce.payment.presentation.controller;
import com.ecommerce.payment.application.service.PaymentApplicationService;
import com.ecommerce.payment.presentation.dto.request.CreatePaymentRequest;
import com.ecommerce.payment.presentation.dto.response.PaymentResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController @RequestMapping("/api/payments") @RequiredArgsConstructor
@Tag(name="Payments", description="Deterministic mock payment processing; never accepts card credentials")
public class PaymentController {
    private final PaymentApplicationService service;
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary="Process a mock payment", description="Set simulateFailure=true for a deterministic failure; false produces success. Never send card numbers, CVVs, or credentials.")
    public PaymentResponse create(@Valid @RequestBody CreatePaymentRequest r){return PaymentResponse.from(service.create(r.operationId()==null?UUID.randomUUID():r.operationId(),r.orderId(),r.amount(),r.currency(),r.paymentMethod(),r.simulateFailure()));}
    @GetMapping("/operations/{operationId}") @Operation(summary="Get a payment by operation ID (reconciliation)")
    public PaymentResponse byOperation(@PathVariable UUID operationId){return PaymentResponse.from(service.findByOperationId(operationId));}
    @GetMapping("/{id}") @Operation(summary="Get a payment")
    public PaymentResponse get(@PathVariable UUID id){return PaymentResponse.from(service.findById(id));}
    @GetMapping("/order/{orderId}") @Operation(summary="List payments for an order")
    public List<PaymentResponse> byOrder(@PathVariable UUID orderId){return service.findByOrderId(orderId).stream().map(PaymentResponse::from).toList();}
    @PostMapping("/{id}/refund") @Operation(summary="Refund a successful mock payment")
    public PaymentResponse refund(@PathVariable UUID id){return PaymentResponse.from(service.refund(id));}
}
