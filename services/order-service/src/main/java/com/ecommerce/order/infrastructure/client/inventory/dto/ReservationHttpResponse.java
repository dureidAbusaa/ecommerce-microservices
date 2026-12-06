package com.ecommerce.order.infrastructure.client.inventory.dto;

import java.time.Instant;
import java.util.UUID;

public record ReservationHttpResponse(UUID id, UUID inventoryId, UUID orderId, int quantity,
                                      String status, Instant createdAt) { }
