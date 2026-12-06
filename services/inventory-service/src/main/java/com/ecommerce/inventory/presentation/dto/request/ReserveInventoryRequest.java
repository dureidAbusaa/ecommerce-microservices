package com.ecommerce.inventory.presentation.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.UUID;

/** operationId is optional; supplying the same operationId makes the call idempotent. */
public record ReserveInventoryRequest(@NotNull UUID productId, @NotNull UUID orderId, @Positive int quantity, UUID operationId) { }
