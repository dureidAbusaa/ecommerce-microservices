package com.ecommerce.order.presentation.dto.response;

import com.ecommerce.order.domain.enums.WorkflowReservationStatus;

import java.util.UUID;

public record WorkflowReservationResponse(UUID operationId, UUID reservationId, UUID productId, int quantity,
                                          WorkflowReservationStatus status) { }
