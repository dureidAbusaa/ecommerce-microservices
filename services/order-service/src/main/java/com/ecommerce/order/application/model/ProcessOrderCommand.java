package com.ecommerce.order.application.model;

import java.util.List;
import java.util.UUID;

public record ProcessOrderCommand(UUID customerId, List<OrderItemCommand> items, String currency,
                                  PaymentMethod paymentMethod, boolean simulatePaymentFailure) { }
