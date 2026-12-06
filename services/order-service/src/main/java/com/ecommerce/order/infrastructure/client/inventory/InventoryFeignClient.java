package com.ecommerce.order.infrastructure.client.inventory;

import com.ecommerce.order.infrastructure.client.inventory.dto.*;
import com.ecommerce.order.infrastructure.config.FeignClientConfig;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@FeignClient(name = "inventory-service", contextId = "inventoryServiceClient", configuration = FeignClientConfig.class)
public interface InventoryFeignClient {
    @PostMapping("/api/inventory/reserve")
    ReservationHttpResponse reserve(@RequestBody ReserveInventoryHttpRequest request);

    @PostMapping("/api/inventory/release")
    ReservationHttpResponse release(@RequestBody ReservationActionHttpRequest request);

    @PostMapping("/api/inventory/commit")
    ReservationHttpResponse commit(@RequestBody ReservationActionHttpRequest request);

    @GetMapping("/api/inventory/operations/{operationId}")
    ReservationHttpResponse getByOperation(@PathVariable("operationId") UUID operationId);

    @GetMapping("/api/inventory/reservations/{id}")
    ReservationHttpResponse getReservation(@PathVariable("id") UUID id);
}
