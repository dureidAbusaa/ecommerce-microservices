package com.ecommerce.inventory.application.service;

import com.ecommerce.inventory.domain.exception.*;
import com.ecommerce.inventory.domain.enums.ReservationStatus;
import com.ecommerce.inventory.domain.model.Inventory;
import com.ecommerce.messaging.idempotency.IdempotencyService;
import com.ecommerce.inventory.domain.model.Reservation;
import com.ecommerce.inventory.domain.repository.InventoryRepository;
import com.ecommerce.inventory.domain.repository.ReservationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class InventoryApplicationService {
    private final InventoryRepository inventoryRepository;
    private final ReservationRepository reservationRepository;
    private final IdempotencyService idempotency;

    @Transactional
    public Inventory create(UUID productId, int initialQuantity) {
        var inventory = inventoryRepository.save(Inventory.create(productId, initialQuantity));
        log.info("Created inventory {} for product {}", inventory.getId(), productId);
        return inventory;
    }

    @Transactional(readOnly = true)
    public List<Inventory> findAll() {
        return inventoryRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Inventory findByProductId(UUID productId) {
        return inventoryRepository.findByProductId(productId).orElseThrow(() -> new InventoryNotFoundException(productId));
    }

    @Transactional
    public Inventory restock(UUID productId, int quantity) {
        var inventory = findByProductId(productId);
        inventory.restock(quantity);
        var saved = inventoryRepository.save(inventory);
        log.info("Restocked product {} by {} units", productId, quantity);
        return saved;
    }

    public sealed interface ReserveOutcome permits ReserveOutcome.Reserved, ReserveOutcome.Rejected {
        record Reserved(Reservation reservation) implements ReserveOutcome { }
        record Rejected(String reason, boolean unknownProduct) implements ReserveOutcome { }
    }

    private static final String RESERVE_SCOPE = "inventory.reserve";

    @Transactional
    public Reservation reserve(UUID productId, UUID orderId, int quantity) {
        var outcome = reserve(UUID.randomUUID(), productId, orderId, quantity);
        if (outcome instanceof ReserveOutcome.Reserved reserved) return reserved.reservation();
        var rejected = (ReserveOutcome.Rejected) outcome;
        if (rejected.unknownProduct()) throw new InventoryNotFoundException(productId);
        throw new ReservationRejectedException(rejected.reason());
    }

    /**
     * Idempotent by operationId: the first outcome (reserved or rejected) is persisted in the ledger in the same
     * transaction as the stock change and replayed for every repeat of the same operation.
     */
    @Transactional
    public ReserveOutcome reserve(UUID operationId, UUID productId, UUID orderId, int quantity) {
        String key = operationId.toString();
        String fingerprint = IdempotencyService.fingerprint(productId + "|" + orderId + "|" + quantity);
        var claim = idempotency.claim(RESERVE_SCOPE, key, fingerprint);
        if (claim instanceof IdempotencyService.Claim.Replay replay) {
            var existing = reservationRepository.findByOperationId(operationId);
            if (existing.isPresent()) return new ReserveOutcome.Reserved(existing.get());
            boolean cancelled = replay.responsePayload() != null && replay.responsePayload().contains("CANCELLED");
            boolean unknown = replay.responsePayload() != null && replay.responsePayload().contains("UNKNOWN_PRODUCT");
            log.info("Replaying stored reservation outcome operationId={} orderId={}", operationId, orderId);
            return new ReserveOutcome.Rejected(cancelled ? "Reservation was cancelled before it was processed"
                    : "Insufficient stock or unknown product", unknown);
        }
        var inventory = inventoryRepository.findByProductIdForUpdate(productId).orElse(null);
        if (inventory == null) {
            idempotency.complete(RESERVE_SCOPE, key, null, "{\"outcome\":\"UNKNOWN_PRODUCT\"}");
            return new ReserveOutcome.Rejected("No inventory exists for product " + productId, true);
        }
        Reservation reservation;
        try {
            reservation = inventory.reserve(operationId, orderId, quantity);
        } catch (InsufficientStockException rejected) {
            idempotency.complete(RESERVE_SCOPE, key, null, "{\"outcome\":\"REJECTED\"}");
            log.warn("Reservation rejected operationId={} productId={} orderId={}: {}", operationId, productId, orderId, rejected.getMessage());
            return new ReserveOutcome.Rejected(rejected.getMessage(), false);
        }
        inventoryRepository.save(inventory);
        var saved = reservationRepository.save(reservation);
        idempotency.complete(RESERVE_SCOPE, key, saved.getId(), "{\"outcome\":\"RESERVED\"}");
        log.info("Reserved {} units of product {} for order {} reservationId={} operationId={}",
                quantity, productId, orderId, saved.getId(), operationId);
        return new ReserveOutcome.Reserved(saved);
    }

    @Transactional(readOnly = true)
    public Optional<Reservation> findByOperationId(UUID operationId) {
        return reservationRepository.findByOperationId(operationId);
    }

    @Transactional
    public Reservation release(UUID reservationId) { return changeReservation(findReservation(reservationId), false); }

    @Transactional
    public Reservation commit(UUID reservationId) { return changeReservation(findReservation(reservationId), true); }

    /** Commit addressed by the original reserve operation; idempotent, fails only for a released/unknown reservation. */
    @Transactional(noRollbackFor = {ReservationNotFoundException.class, InvalidReservationStateException.class})
    public Reservation commitByOperation(UUID reserveOperationId) {
        var reservation = reservationRepository.findByOperationId(reserveOperationId)
                .orElseThrow(() -> new ReservationNotFoundException(reserveOperationId));
        return changeReservation(reservation, true);
    }

    /**
     * Release addressed by the original reserve operation. When the reserve command has not been processed yet a
     * tombstone is written so that it is rejected if it arrives later; the result is empty in that case.
     */
    @Transactional(noRollbackFor = {ReservationNotFoundException.class, InvalidReservationStateException.class})
    public Optional<Reservation> releaseByOperation(UUID reserveOperationId) {
        var existing = reservationRepository.findByOperationId(reserveOperationId);
        if (existing.isEmpty()) {
            if (idempotency.claim(RESERVE_SCOPE, reserveOperationId.toString(), IdempotencyService.TOMBSTONE)
                    instanceof IdempotencyService.Claim.Fresh)
                idempotency.complete(RESERVE_SCOPE, reserveOperationId.toString(), null, "{\"outcome\":\"CANCELLED\"}");
            existing = reservationRepository.findByOperationId(reserveOperationId);
            if (existing.isEmpty()) return Optional.empty();
        }
        return Optional.of(changeReservation(existing.get(), false));
    }

    @Transactional(readOnly = true)
    public Reservation findReservation(UUID reservationId) {
        return reservationRepository.findById(reservationId)
                .orElseThrow(() -> new ReservationNotFoundException(reservationId));
    }

    @Transactional(readOnly = true)
    public Reservation findReservationByOperation(UUID operationId) {
        return reservationRepository.findByOperationId(operationId)
                .orElseThrow(() -> new ReservationNotFoundException(operationId));
    }

    private Reservation changeReservation(Reservation current, boolean commit) {
        var target = commit ? ReservationStatus.COMMITTED : ReservationStatus.RELEASED;
        var inventory = inventoryRepository.findByIdForUpdate(current.getInventoryId())
                .orElseThrow(() -> new IllegalStateException("Reservation inventory no longer exists"));
        // Re-read under the inventory lock so concurrent commit/release of one reservation serialize.
        var reservation = reservationRepository.findById(current.getId()).orElseThrow();
        if (reservation.getStatus() == target) return reservation;
        if (commit) inventory.commit(reservation);
        else inventory.release(reservation);
        inventoryRepository.save(inventory);
        var saved = reservationRepository.save(reservation);
        log.info("{} reservation {}", commit ? "Committed" : "Released", saved.getId());
        return saved;
    }
}
