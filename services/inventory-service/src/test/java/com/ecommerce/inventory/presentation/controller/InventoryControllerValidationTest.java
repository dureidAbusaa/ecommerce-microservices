package com.ecommerce.inventory.presentation.controller;

import com.ecommerce.inventory.application.service.InventoryApplicationService;
import com.ecommerce.inventory.presentation.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.*;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class InventoryControllerValidationTest {
    MockMvc mvc;
    @BeforeEach void setUp(){mvc=MockMvcBuilders.standaloneSetup(new InventoryController(mock(InventoryApplicationService.class))).setControllerAdvice(new GlobalExceptionHandler()).build();}
    @Test void rejectsNonPositiveRestock() throws Exception {
        mvc.perform(patch("/api/inventory/00000000-0000-0000-0000-000000000001/restock").contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":0}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
    }
}
