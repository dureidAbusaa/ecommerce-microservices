package com.ecommerce.inventory.infrastructure.persistence.mapper;

import com.ecommerce.inventory.domain.model.Reservation;
import com.ecommerce.inventory.infrastructure.persistence.entity.ReservationEntity;
import org.springframework.stereotype.Component;

@Component
public class ReservationPersistenceMapper {
    public ReservationEntity toEntity(Reservation reservation) {
        return new ReservationEntity(reservation.getId(), reservation.getOperationId(), reservation.getInventoryId(), reservation.getOrderId(),
                reservation.getQuantity(), reservation.getStatus(), reservation.getCreatedAt());
    }
    public Reservation toDomain(ReservationEntity entity) {
        return Reservation.reconstitute(entity.getId(), entity.getOperationId(), entity.getInventoryId(), entity.getOrderId(), entity.getQuantity(),
                entity.getStatus(), entity.getCreatedAt());
    }
}
