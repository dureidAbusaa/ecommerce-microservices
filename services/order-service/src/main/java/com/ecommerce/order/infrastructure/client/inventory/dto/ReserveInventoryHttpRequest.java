package com.ecommerce.order.infrastructure.client.inventory.dto;

import java.util.UUID;

public record ReserveInventoryHttpRequest(UUID productId, UUID orderId, int quantity, UUID operationId) { }
