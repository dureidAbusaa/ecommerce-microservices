package com.ecommerce.order.domain.model;

import java.util.UUID;

/** Side effects the workflow asks its coordinator to perform in the same local transaction. */
public sealed interface SagaAction {
    UUID operationId();

    record ReserveInventory(UUID operationId, UUID productId, int quantity) implements SagaAction { }
    record CommitInventory(UUID operationId, UUID reserveOperationId) implements SagaAction { }
    record ReleaseInventory(UUID operationId, UUID reserveOperationId) implements SagaAction { }
    record ProcessPayment(UUID operationId) implements SagaAction { }
    record RefundPayment(UUID operationId, UUID paymentOperationId) implements SagaAction { }
    record ConfirmOrder(UUID operationId) implements SagaAction { }
    record CancelOrder(UUID operationId, String reason) implements SagaAction { }

    default boolean isCommand() { return !(this instanceof ConfirmOrder || this instanceof CancelOrder); }
}
