package com.ecommerce.inventory.infrastructure.persistence.repository;

import com.ecommerce.inventory.domain.model.Inventory;
import com.ecommerce.inventory.domain.repository.InventoryRepository;
import com.ecommerce.inventory.infrastructure.persistence.mapper.InventoryPersistenceMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.*;

@Repository
@RequiredArgsConstructor
public class InventoryRepositoryAdapter implements InventoryRepository {
    private final JpaInventoryRepository repository;
    private final InventoryPersistenceMapper mapper;

    @Override
    public Inventory save(Inventory value) {
        return mapper.toDomain(repository.saveAndFlush(mapper.toEntity(value)));
    }

    @Override
    public Optional<Inventory> findByProductId(UUID id) {
        return repository.findByProductId(id).map(mapper::toDomain);
    }

    @Override
    public Optional<Inventory> findById(UUID id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public Optional<Inventory> findByProductIdForUpdate(UUID id) {
        return repository.findByProductIdForUpdate(id).map(mapper::toDomain);
    }

    @Override
    public Optional<Inventory> findByIdForUpdate(UUID id) {
        return repository.findByIdForUpdate(id).map(mapper::toDomain);
    }

    @Override
    public List<Inventory> findAll() {
        return repository.findAll().stream().map(mapper::toDomain).toList();
    }
}
