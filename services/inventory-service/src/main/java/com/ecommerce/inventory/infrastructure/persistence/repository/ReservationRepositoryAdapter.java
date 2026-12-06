package com.ecommerce.inventory.infrastructure.persistence.repository;

import com.ecommerce.inventory.domain.model.Reservation;
import com.ecommerce.inventory.domain.repository.ReservationRepository;
import com.ecommerce.inventory.infrastructure.persistence.mapper.ReservationPersistenceMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class ReservationRepositoryAdapter implements ReservationRepository {
    private final JpaReservationRepository repository;
    private final ReservationPersistenceMapper mapper;

    @Override
    public Reservation save(Reservation value) {
        return mapper.toDomain(repository.save(mapper.toEntity(value)));
    }

    @Override
    public Optional<Reservation> findById(UUID id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public Optional<Reservation> findByOperationId(UUID operationId) {
        return repository.findByOperationId(operationId).map(mapper::toDomain);
    }
}
