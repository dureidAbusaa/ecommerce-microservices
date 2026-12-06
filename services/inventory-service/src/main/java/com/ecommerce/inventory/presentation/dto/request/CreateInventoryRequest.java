package com.ecommerce.inventory.presentation.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.UUID;

public record CreateInventoryRequest(@NotNull UUID productId, @PositiveOrZero int initialQuantity) {
}
