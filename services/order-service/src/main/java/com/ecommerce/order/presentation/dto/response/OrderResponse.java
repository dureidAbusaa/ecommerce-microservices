package com.ecommerce.order.presentation.dto.response;

import com.ecommerce.order.domain.enums.OrderStatus;
import com.ecommerce.order.domain.model.Order;
import com.ecommerce.order.application.model.OrderDetails;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderResponse(UUID id, UUID customerId, List<OrderItemResponse> items,
                            OrderStatus status, Instant createdAt, BigDecimal totalAmount,
                            OrderWorkflowResponse workflow) {
    public static OrderResponse from(OrderDetails details) {
        Order order = details.order();
        var items = order.getItems().stream()
                .map(item -> new OrderItemResponse(item.getId(), item.getProductId(), item.getQuantity(),
                        item.getUnitPrice(), item.calculateSubtotal()))
                .toList();
        return new OrderResponse(order.getId(), order.getCustomerId(), items, order.getStatus(),
                order.getCreatedAt(), order.getTotalAmount(), OrderWorkflowResponse.from(details.workflow()));
    }
}
