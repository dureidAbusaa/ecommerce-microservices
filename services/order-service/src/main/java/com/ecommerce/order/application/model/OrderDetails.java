package com.ecommerce.order.application.model;

import com.ecommerce.order.domain.model.Order;
import com.ecommerce.order.domain.model.OrderWorkflow;

public record OrderDetails(Order order, OrderWorkflow workflow) { }
