package com.ecommerce.inventory.domain.repository;

import com.ecommerce.inventory.domain.model.Inventory;
import java.util.*;

public interface InventoryRepository {
    Inventory save(Inventory inventory);
    Optional<Inventory> findByProductId(UUID productId);
    Optional<Inventory> findById(UUID id);
    Optional<Inventory> findByProductIdForUpdate(UUID productId);
    Optional<Inventory> findByIdForUpdate(UUID id);
    List<Inventory> findAll();
}
