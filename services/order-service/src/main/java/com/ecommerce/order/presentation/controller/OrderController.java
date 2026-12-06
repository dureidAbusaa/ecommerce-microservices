package com.ecommerce.order.presentation.controller;

import com.ecommerce.order.domain.enums.WorkflowMode;
import org.springframework.http.ResponseEntity;
import java.net.URI;

import com.ecommerce.order.application.model.OrderItemCommand;
import com.ecommerce.order.application.model.ProcessOrderCommand;
import com.ecommerce.order.application.service.*;
import com.ecommerce.order.presentation.dto.request.CreateOrderRequest;
import com.ecommerce.order.presentation.dto.response.OrderResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
@Tag(name = "Orders", description = "Run the integrated purchase workflow and query order aggregates")
public class OrderController {
    private final OrderApplicationService service;
    private final OrderProcessingService processingService;
    private final OrderTransactionService transactions;
    private final SagaRecoveryService recovery;
    @org.springframework.beans.factory.annotation.Value("#{'asynchronous'.equalsIgnoreCase('${app.workflow.mode:asynchronous}')}")
    private boolean asynchronous;

    @PostMapping
    @Operation(
            summary = "Submit a purchase",
            description = "Asynchronous mode (default): durably persists a PENDING order plus the saga start commands in one "
                    + "transaction and returns 202 Accepted; poll GET /api/orders/{id}. Synchronous mode runs the Feign workflow "
                    + "and returns 201. Send an Idempotency-Key header to make retries safe. Unit prices remain "
                    + "client-supplied for training only."
    )
    public ResponseEntity<OrderResponse> create(@Valid @RequestBody CreateOrderRequest request,
                                                @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        if (idempotencyKey != null && (idempotencyKey.isBlank() || idempotencyKey.length() > 160))
            throw new com.ecommerce.order.domain.exception.DomainValidationException("Idempotency-Key must be 1-160 characters");
        var items = request.items().stream()
                .map(item -> new OrderItemCommand(item.productId(), item.quantity(), item.unitPrice()))
                .toList();
        var command = new ProcessOrderCommand(request.customerId(), items, request.currency(),
                request.paymentMethod(), request.simulatePaymentFailure());
        if (asynchronous) {
            var created = transactions.createPending(command, idempotencyKey, WorkflowMode.ASYNCHRONOUS);
            var builder = ResponseEntity.accepted()
                    .location(URI.create("/api/orders/" + created.details().order().getId()));
            if (created.replayed()) builder.header("Idempotent-Replay", "true");
            return builder.body(OrderResponse.from(created.details()));
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(OrderResponse.from(processingService.process(command, idempotencyKey)));
    }

    @PostMapping("/{id}/reconcile")
    @Operation(summary = "Reconcile an unfinished asynchronous order",
            description = "Queries inventory and payment synchronously through Feign, applies any definitive outcome, and re-sends "
                    + "commands whose outcome is still unknown. Safe to call repeatedly.")
    public OrderResponse reconcile(@PathVariable UUID id) {
        recovery.recover(id);
        return OrderResponse.from(service.findDetailsById(id));
    }

    @GetMapping
    @Operation(summary = "List all orders")
    public List<OrderResponse> findAll() {
        return service.findAllDetails().stream().map(OrderResponse::from).toList();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get an order")
    public OrderResponse findById(@PathVariable UUID id) {
        return OrderResponse.from(service.findDetailsById(id));
    }

    @GetMapping("/customer/{customerId}")
    @Operation(summary = "List a customer's orders")
    public List<OrderResponse> findByCustomer(@PathVariable UUID customerId) {
        return service.findDetailsByCustomerId(customerId).stream().map(OrderResponse::from).toList();
    }
}
