package com.ecommerce.order.application.port;

import com.ecommerce.order.domain.model.OrderWorkflow;
import com.ecommerce.order.domain.model.SagaAction;

import java.math.BigDecimal;
import java.util.List;

/** Durably enqueues saga commands; must be called inside the transaction that persisted the state change. */
public interface SagaCommandPublisher {
    void publish(OrderWorkflow workflow, BigDecimal orderTotal, List<SagaAction> commands);
}
