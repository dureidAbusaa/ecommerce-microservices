package com.ecommerce.order.application.model;

import java.util.UUID;

public record ReserveInventoryCommand(UUID operationId, UUID productId, UUID orderId, int quantity) { }
