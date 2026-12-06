package com.ecommerce.payment.presentation.controller;

import com.ecommerce.payment.application.service.PaymentApplicationService;
import com.ecommerce.payment.presentation.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.*;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PaymentControllerValidationTest {
    MockMvc mvc;
    @BeforeEach void setUp(){mvc=MockMvcBuilders.standaloneSetup(new PaymentController(mock(PaymentApplicationService.class))).setControllerAdvice(new GlobalExceptionHandler()).build();}
    @Test void rejectsZeroPaymentWithoutSensitiveFields() throws Exception {
        mvc.perform(post("/api/payments").contentType(MediaType.APPLICATION_JSON).content("""
                {"orderId":"00000000-0000-0000-0000-000000000001","amount":0,"currency":"USD","paymentMethod":"MOCK"}
                """))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
    }
}
