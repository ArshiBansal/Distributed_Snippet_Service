package com.distributedsnippetservice.common;

import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GlobalExceptionHandlerTest {
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new BindingController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void malformedJsonUsesApiErrorResponseShape() throws Exception {
        mockMvc.perform(post("/binding")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\":"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.error").value("Request body is invalid."))
                .andExpect(jsonPath("$.status").doesNotExist());
    }

    @Test
    void optimisticLockConflictUsesConflictApiErrorResponse() throws Exception {
        mockMvc.perform(post("/binding/optimistic-conflict"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.error")
                        .value("This record was updated by another request. Please retry."));
    }

    @RestController
    private static class BindingController {
        @PostMapping("/binding")
        void bind(@RequestBody BindingRequest request) {
        }

        @PostMapping("/binding/optimistic-conflict")
        void optimisticConflict() {
            throw new OptimisticLockingFailureException("stale update");
        }
    }

    private record BindingRequest(String value) {
    }
}
