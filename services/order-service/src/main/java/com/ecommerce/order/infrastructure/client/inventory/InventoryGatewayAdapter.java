package com.ecommerce.order.infrastructure.client.inventory;

import io.github.resilience4j.bulkhead.annotation.Bulkhead;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import java.util.Optional;

import com.ecommerce.order.application.exception.*;
import com.ecommerce.order.application.model.*;
import com.ecommerce.order.application.port.InventoryGateway;
import com.ecommerce.order.infrastructure.client.inventory.dto.*;
import com.ecommerce.order.infrastructure.exception.RemoteExceptionTranslator;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class InventoryGatewayAdapter implements InventoryGateway {
    private final InventoryFeignClient client;

    @Override
    @CircuitBreaker(name = "inventory") @Bulkhead(name = "inventory")
    public InventoryReservationResult reserve(ReserveInventoryCommand command) {
        try {
            return map(client.reserve(new ReserveInventoryHttpRequest(command.productId(), command.orderId(), command.quantity(), command.operationId())), "reserve");
        } catch (FeignException exception) {
            if (exception.status() == 404 || exception.status() == 409)
                throw new InventoryRejectedException("Inventory rejected reservation for product " + command.productId());
            throw RemoteExceptionTranslator.translate("inventory-service", "reserve", exception);
        }
    }

    @Override @CircuitBreaker(name = "inventory") @Bulkhead(name = "inventory")
    public InventoryReservationResult release(UUID id) { return action(id, "release"); }
    @Override @CircuitBreaker(name = "inventory") @Bulkhead(name = "inventory")
    public InventoryReservationResult commit(UUID id) { return action(id, "commit"); }

    @Override
    @Retry(name = "inventoryLookup") @CircuitBreaker(name = "inventory") @Bulkhead(name = "inventory")
    public Optional<InventoryReservationResult> findByOperation(UUID operationId) {
        try { return Optional.of(map(client.getByOperation(operationId), "operation lookup")); }
        catch (FeignException exception) {
            if (exception.status() == 404) return Optional.empty();
            throw RemoteExceptionTranslator.translate("inventory-service", "operation lookup", exception);
        }
    }

    @Override
    @Retry(name = "inventoryLookup") @CircuitBreaker(name = "inventory") @Bulkhead(name = "inventory")
    public InventoryReservationResult getReservation(UUID id) {
        try { return map(client.getReservation(id), "lookup"); }
        catch (FeignException exception) { throw RemoteExceptionTranslator.translate("inventory-service", "lookup", exception); }
    }

    private InventoryReservationResult action(UUID id, String operation) {
        try {
            var request = new ReservationActionHttpRequest(id);
            return map(operation.equals("release") ? client.release(request) : client.commit(request), operation);
        } catch (FeignException exception) {
            throw RemoteExceptionTranslator.translate("inventory-service", operation, exception);
        }
    }

    private InventoryReservationResult map(ReservationHttpResponse response, String operation) {
        try {
            if (response == null || response.id() == null || response.inventoryId() == null || response.orderId() == null || response.quantity() <= 0)
                throw new InvalidRemoteResponseException("Inventory returned an incomplete " + operation + " response");
            return new InventoryReservationResult(response.id(), response.inventoryId(), response.orderId(), response.quantity(),
                    ReservationState.valueOf(response.status()));
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new InvalidRemoteResponseException("Inventory returned an invalid " + operation + " response", exception);
        }
    }
}
