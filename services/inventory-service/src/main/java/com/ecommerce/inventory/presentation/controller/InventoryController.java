package com.ecommerce.inventory.presentation.controller;

import com.ecommerce.inventory.application.service.InventoryApplicationService;
import com.ecommerce.inventory.presentation.dto.request.*;
import com.ecommerce.inventory.presentation.dto.response.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
@Tag(name = "Inventory", description = "Stock and reservation management")
public class InventoryController {
    private final InventoryApplicationService service;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create product inventory")
    public InventoryResponse create(@Valid @RequestBody CreateInventoryRequest request) {
        return InventoryResponse.from(service.create(request.productId(), request.initialQuantity()));
    }

    @GetMapping
    @Operation(summary = "List inventory records")
    public List<InventoryResponse> all() {
        return service.findAll().stream().map(InventoryResponse::from).toList();
    }

    @GetMapping("/{productId}")
    @Operation(summary = "Get inventory by product")
    public InventoryResponse get(@PathVariable UUID productId) {
        return InventoryResponse.from(service.findByProductId(productId));
    }

    @PatchMapping("/{productId}/restock")
    @Operation(summary = "Add available stock")
    public InventoryResponse restock(@PathVariable UUID productId, @Valid @RequestBody RestockRequest request) {
        return InventoryResponse.from(service.restock(productId, request.quantity()));
    }

    @PostMapping("/reserve")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Reserve product stock")
    public ReservationResponse reserve(@Valid @RequestBody ReserveInventoryRequest request) {
        var operationId = request.operationId() == null ? java.util.UUID.randomUUID() : request.operationId();
        var outcome = service.reserve(operationId, request.productId(), request.orderId(), request.quantity());
        if (outcome instanceof InventoryApplicationService.ReserveOutcome.Reserved reserved)
            return ReservationResponse.from(reserved.reservation());
        var rejected = (InventoryApplicationService.ReserveOutcome.Rejected) outcome;
        if (rejected.unknownProduct()) throw new com.ecommerce.inventory.domain.exception.InventoryNotFoundException(request.productId());
        throw new com.ecommerce.inventory.domain.exception.ReservationRejectedException(rejected.reason());
    }

    @PostMapping("/release")
    @Operation(summary = "Release a reservation")
    public ReservationResponse release(@Valid @RequestBody ReservationActionRequest request) {
        return ReservationResponse.from(service.release(request.reservationId()));
    }

    @PostMapping("/commit")
    @Operation(summary = "Commit a reservation")
    public ReservationResponse commit(@Valid @RequestBody ReservationActionRequest request) {
        return ReservationResponse.from(service.commit(request.reservationId()));
    }

    @GetMapping("/operations/{operationId}")
    @Operation(summary = "Get a reservation by its reserve operation ID (reconciliation)")
    public ReservationResponse byOperation(@PathVariable UUID operationId) {
        return ReservationResponse.from(service.findReservationByOperation(operationId));
    }

    @GetMapping("/reservations/{id}")
    @Operation(summary = "Get a reservation for workflow reconciliation")
    public ReservationResponse reservation(@PathVariable UUID id) {
        return ReservationResponse.from(service.findReservation(id));
    }
}
