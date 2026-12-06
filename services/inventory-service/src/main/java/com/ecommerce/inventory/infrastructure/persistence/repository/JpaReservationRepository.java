package com.ecommerce.inventory.infrastructure.persistence.repository;

import com.ecommerce.inventory.infrastructure.persistence.entity.ReservationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;
import java.util.Optional;

public interface JpaReservationRepository extends JpaRepository<ReservationEntity, UUID> {
    Optional<ReservationEntity> findByOperationId(UUID operationId);
}
