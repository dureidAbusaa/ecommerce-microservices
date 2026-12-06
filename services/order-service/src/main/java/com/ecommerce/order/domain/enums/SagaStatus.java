package com.ecommerce.order.domain.enums;

public enum SagaStatus {
    IN_PROGRESS, COMPENSATING, COMPLETED, COMPENSATED, RECOVERY_REQUIRED, MANUAL_INTERVENTION_REQUIRED;

    public boolean isActive() { return this == IN_PROGRESS || this == COMPENSATING || this == RECOVERY_REQUIRED; }
}
