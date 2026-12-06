package com.ecommerce.order.infrastructure.client.payment;

import com.ecommerce.order.infrastructure.client.payment.dto.*;
import com.ecommerce.order.infrastructure.config.FeignClientConfig;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@FeignClient(name = "payment-service", contextId = "paymentServiceClient", configuration = FeignClientConfig.class)
public interface PaymentFeignClient {
    @PostMapping("/api/payments")
    PaymentHttpResponse process(@RequestBody ProcessPaymentHttpRequest request);

    @GetMapping("/api/payments/operations/{operationId}")
    PaymentHttpResponse getByOperation(@PathVariable("operationId") UUID operationId);

    @GetMapping("/api/payments/{id}")
    PaymentHttpResponse getPayment(@PathVariable("id") UUID id);

    @PostMapping("/api/payments/{id}/refund")
    PaymentHttpResponse refund(@PathVariable("id") UUID id);
}
