package com.ecommerce.payment.presentation.dto.request;
import com.ecommerce.payment.domain.enums.PaymentMethod;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.UUID;
public record CreatePaymentRequest(
        @NotNull UUID orderId,
        @NotNull @DecimalMin(value="0.01") BigDecimal amount,
        @NotBlank @Pattern(regexp="[A-Z]{3}") String currency,
        @NotNull PaymentMethod paymentMethod,
        boolean simulateFailure,
        UUID operationId
) { }
