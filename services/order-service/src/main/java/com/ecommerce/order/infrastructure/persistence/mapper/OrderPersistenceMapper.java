package com.ecommerce.order.infrastructure.persistence.mapper;

import com.ecommerce.order.domain.model.Order;
import com.ecommerce.order.domain.model.OrderItem;
import com.ecommerce.order.infrastructure.persistence.entity.OrderEntity;
import com.ecommerce.order.infrastructure.persistence.entity.OrderItemEntity;
import org.springframework.stereotype.Component;

@Component
public class OrderPersistenceMapper {
    public OrderEntity toEntity(Order order) {
        var entity = new OrderEntity(order.getId(), order.getCustomerId(), order.getStatus(), order.getCreatedAt());
        entity.replaceItems(order.getItems().stream()
                .map(item -> new OrderItemEntity(item.getId(), item.getProductId(), item.getQuantity(), item.getUnitPrice()))
                .toList());
        return entity;
    }

    public Order toDomain(OrderEntity entity) {
        var items = entity.getItems().stream()
                .map(item -> OrderItem.reconstitute(item.getId(), item.getProductId(), item.getQuantity(), item.getUnitPrice()))
                .toList();
        return Order.reconstitute(entity.getId(), entity.getCustomerId(), items, entity.getStatus(), entity.getCreatedAt());
    }
}
