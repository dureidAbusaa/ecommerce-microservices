package com.ecommerce.inventory.presentation.dto.request;

import jakarta.validation.constraints.Positive;
public record RestockRequest(@Positive int quantity) { }
