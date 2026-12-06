package com.ecommerce.inventory.presentation.dto.request;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record ReservationActionRequest(@NotNull UUID reservationId) { }
