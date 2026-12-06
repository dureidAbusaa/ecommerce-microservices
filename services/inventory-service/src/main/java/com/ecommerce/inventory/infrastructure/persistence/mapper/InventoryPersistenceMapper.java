package com.ecommerce.inventory.infrastructure.persistence.mapper;

import com.ecommerce.inventory.domain.model.Inventory;
import com.ecommerce.inventory.infrastructure.persistence.entity.InventoryEntity;
import org.springframework.stereotype.Component;

@Component
public class InventoryPersistenceMapper {
    public InventoryEntity toEntity(Inventory inventory) {
        return new InventoryEntity(inventory.getId(), inventory.getProductId(), inventory.getAvailableQuantity(),
                inventory.getReservedQuantity(), inventory.getUpdatedAt(), inventory.getVersion());
    }
    public Inventory toDomain(InventoryEntity entity) {
        return Inventory.reconstitute(entity.getId(), entity.getProductId(), entity.getAvailableQuantity(),
                entity.getReservedQuantity(), entity.getUpdatedAt(), entity.getVersion());
    }
}
