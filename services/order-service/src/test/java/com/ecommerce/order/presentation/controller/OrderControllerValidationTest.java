package com.ecommerce.order.presentation.controller;

import com.ecommerce.order.application.service.OrderApplicationService;
import com.ecommerce.order.application.service.OrderProcessingService;
import com.ecommerce.order.presentation.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class OrderControllerValidationTest {
    MockMvc mvc;
    @BeforeEach void setUp() { mvc = MockMvcBuilders.standaloneSetup(new OrderController(mock(OrderApplicationService.class), mock(OrderProcessingService.class), mock(com.ecommerce.order.application.service.OrderTransactionService.class), mock(com.ecommerce.order.application.service.SagaRecoveryService.class))).setControllerAdvice(new GlobalExceptionHandler()).build(); }
    @Test void rejectsInvalidNestedCreateRequestAsProblemDetail() throws Exception {
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("""
                {"customerId":"00000000-0000-0000-0000-000000000001","items":[]}
                """))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
    }

    @Test void manualConfirmationEndpointIsNotExposed() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .patch("/api/orders/00000000-0000-0000-0000-000000000001/confirm"))
                .andExpect(status().isNotFound());
    }
}
