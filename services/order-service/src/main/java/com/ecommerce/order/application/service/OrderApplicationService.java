package com.ecommerce.order.application.service;

import com.ecommerce.order.domain.exception.OrderNotFoundException;
import com.ecommerce.order.domain.model.Order;
import com.ecommerce.order.domain.repository.OrderRepository;
import com.ecommerce.order.domain.repository.OrderWorkflowRepository;
import com.ecommerce.order.application.model.OrderDetails;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderApplicationService {
    private final OrderRepository repository;
    private final OrderWorkflowRepository workflowRepository;

    @Transactional(readOnly = true)
    public List<Order> findAll() { return repository.findAll(); }

    @Transactional(readOnly = true)
    public List<OrderDetails> findAllDetails() { return withWorkflows(repository.findAll()); }

    @Transactional(readOnly = true)
    public Order findById(UUID id) { return repository.findById(id).orElseThrow(() -> new OrderNotFoundException(id)); }

    @Transactional(readOnly = true)
    public OrderDetails findDetailsById(UUID id) {
        var order = findById(id);
        return new OrderDetails(order, workflowRepository.findByOrderId(id).orElse(null));
    }

    @Transactional(readOnly = true)
    public List<Order> findByCustomerId(UUID customerId) { return repository.findByCustomerId(customerId); }

    @Transactional(readOnly = true)
    public List<OrderDetails> findDetailsByCustomerId(UUID customerId) {
        return withWorkflows(repository.findByCustomerId(customerId));
    }

    private List<OrderDetails> withWorkflows(List<Order> orders) {
        var workflows = workflowRepository.findAll().stream()
                .collect(Collectors.toMap(value -> value.getOrderId(), Function.identity()));
        return orders.stream().map(order -> new OrderDetails(order, workflows.get(order.getId()))).toList();
    }
}
