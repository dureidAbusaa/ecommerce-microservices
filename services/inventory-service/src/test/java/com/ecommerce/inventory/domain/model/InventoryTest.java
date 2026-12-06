package com.ecommerce.inventory.domain.model;

import com.ecommerce.inventory.domain.enums.ReservationStatus;
import com.ecommerce.inventory.domain.exception.*;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class InventoryTest {
    @Test void reserveReleaseAndCommitAdjustStock() {
        var inventory = Inventory.create(UUID.randomUUID(), 10);
        var released = inventory.reserve(UUID.randomUUID(), 3);
        assertEquals(7, inventory.getAvailableQuantity()); assertEquals(3, inventory.getReservedQuantity());
        inventory.release(released);
        assertEquals(10, inventory.getAvailableQuantity()); assertEquals(0, inventory.getReservedQuantity());
        assertEquals(ReservationStatus.RELEASED, released.getStatus());
        var committed = inventory.reserve(UUID.randomUUID(), 4);
        inventory.commit(committed);
        assertEquals(6, inventory.getAvailableQuantity()); assertEquals(0, inventory.getReservedQuantity());
        assertEquals(ReservationStatus.COMMITTED, committed.getStatus());
    }
    @Test void rejectsInsufficientAndInvalidQuantities() {
        var inventory = Inventory.create(UUID.randomUUID(), 2);
        assertThrows(InsufficientStockException.class, () -> inventory.reserve(UUID.randomUUID(), 3));
        assertThrows(DomainValidationException.class, () -> inventory.restock(0));
    }
    @Test void repeatedStateChangeDoesNotModifyStock() {
        var inventory = Inventory.create(UUID.randomUUID(), 5);
        var reservation = inventory.reserve(UUID.randomUUID(), 2);
        inventory.release(reservation);
        assertThrows(InvalidReservationStateException.class, () -> inventory.release(reservation));
        assertEquals(5, inventory.getAvailableQuantity()); assertEquals(0, inventory.getReservedQuantity());
    }
    @Test void reconstitutionPreservesVersion() {
        var value = Inventory.reconstitute(UUID.randomUUID(), UUID.randomUUID(), 4, 2, Instant.now(), 7);
        assertEquals(7, value.getVersion());
    }
}
