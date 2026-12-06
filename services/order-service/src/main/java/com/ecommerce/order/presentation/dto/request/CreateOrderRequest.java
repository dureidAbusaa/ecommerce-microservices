package com.ecommerce.order.presentation.dto.request;

import com.ecommerce.order.application.model.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.List;
import java.util.UUID;

public record CreateOrderRequest(
        @NotNull UUID customerId,
        @NotEmpty List<@Valid CreateOrderItemRequest> items,
        @Pattern(regexp = "[A-Z]{3}") String currency,
        PaymentMethod paymentMethod,
        boolean simulatePaymentFailure
) {
    public CreateOrderRequest {
        currency = currency == null ? "USD" : currency;
        paymentMethod = paymentMethod == null ? PaymentMethod.MOCK : paymentMethod;
    }
}
