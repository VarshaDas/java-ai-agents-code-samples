package com.varshadas.bedrock.controller;

import com.varshadas.bedrock.service.ModelOrchestratorService;
import com.varshadas.bedrock.service.ModelOrchestratorService.ModelResult;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The "no fallback" endpoint must turn a model outage into a clear HTTP 503, the contrast to the resilient path. */
class ResilientFallbackControllerTest {

    private static final String OUTAGE = "503 Service Unavailable: Primary foundation model throttled/unreachable";

    private final ModelOrchestratorService orchestrator = mock(ModelOrchestratorService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ResilientFallbackController(orchestrator)).build();

    @Test
    void noFallbackReturns503WithTheOutageMessageWhenTheModelFails() throws Exception {
        when(orchestrator.callPrimaryWithoutFallback("hi", true)).thenThrow(new RuntimeException(OUTAGE));

        mvc.perform(post("/demo/chat/resilient/no-fallback").header("X-Simulate-Outage", "true")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"hi\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("model_unavailable"))
                .andExpect(jsonPath("$.message").value(OUTAGE));
    }

    @Test
    void noFallbackAnswersNormallyWhenTheModelIsUp() throws Exception {
        when(orchestrator.callPrimaryWithoutFallback("hi", false))
                .thenReturn(new ModelResult("hello", "primary", "model-x", null, 12));

        mvc.perform(post("/demo/chat/resilient/no-fallback")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"hi\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modelPath").value("primary"))
                .andExpect(jsonPath("$.circuitState").value("NONE"));
    }
}
