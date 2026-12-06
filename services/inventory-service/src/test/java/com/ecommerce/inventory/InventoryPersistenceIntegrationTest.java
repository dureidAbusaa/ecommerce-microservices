package com.ecommerce.inventory;

import com.ecommerce.inventory.domain.model.Inventory;
import com.ecommerce.inventory.domain.repository.InventoryRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class InventoryPersistenceIntegrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", POSTGRES::getJdbcUrl); r.add("spring.datasource.username", POSTGRES::getUsername); r.add("spring.datasource.password", POSTGRES::getPassword);
    }
    @Autowired InventoryRepository repository;
    @Test void migrationRoundTripAndOptimisticLockingWork() {
        var saved = repository.save(Inventory.create(UUID.randomUUID(), 10));
        var first = repository.findById(saved.getId()).orElseThrow();
        var stale = repository.findById(saved.getId()).orElseThrow();
        assertEquals(saved.getVersion(), first.getVersion());
        first.restock(1); repository.save(first);
        stale.restock(1);
        assertThrows(ObjectOptimisticLockingFailureException.class, () -> repository.save(stale));
    }
}
