package com.ecommerce.inventory.domain.exception;

public class ReservationRejectedException extends RuntimeException {
    public ReservationRejectedException(String message) { super(message); }
}
