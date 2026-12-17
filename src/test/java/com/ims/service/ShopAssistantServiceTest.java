package com.ims.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ims.dto.analytics.ProductPerformanceDTO;
import com.ims.entity.Branch;
import com.ims.repository.BranchRepository;
import com.ims.service.TransferService;
import com.ims.util.SecurityUtils;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ShopAssistantServiceTest {

    @Test
    void callsOnlyReadOnlyToolsAndReturnsGroundingSources() throws Exception {
        AnalyticsService analyticsService = mock(AnalyticsService.class);
        DebtService debtService = mock(DebtService.class);
        InventoryService inventoryService = mock(InventoryService.class);
        BranchRepository branchRepository = mock(BranchRepository.class);
        TransferService transferService = mock(TransferService.class);
        SecurityUtils securityUtils = mock(SecurityUtils.class);
        Branch branch = Branch.builder().id(5L).name("Douala").code("DLA").build();
        when(securityUtils.resolveBranchId(5L)).thenReturn(5L);
        when(branchRepository.findById(5L)).thenReturn(Optional.of(branch));
        when(analyticsService.getTopProducts(any(LocalDateTime.class), any(LocalDateTime.class),
                eq(Integer.MAX_VALUE), eq(5L)))
                .thenReturn(List.of(ProductPerformanceDTO.builder()
                        .productName("Brake pads")
                        .quantitySold(12)
                        .totalRevenue(new BigDecimal("240.00"))
                        .build()));

        AtomicInteger requestCount = new AtomicInteger();
        List<String> requestBodies = new CopyOnWriteArrayList<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/chat/completions", exchange -> {
            requestBodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            int currentRequest = requestCount.incrementAndGet();
            String response = currentRequest == 1
                    ? """
                      {"choices":[{"message":{"role":"assistant","tool_calls":[{"id":"call-1","type":"function","function":{"name":"top_products","arguments":"{\\"days\\":7,\\"branchId\\":5}"}}]},"finish_reason":"tool_calls"}]}
                      """
                    : """
                      {"choices":[{"message":{"role":"assistant","content":"Brake pads sold 12 units in Douala."},"finish_reason":"stop"}]}
                      """;
            byte[] responseBytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, responseBytes.length);
            exchange.getResponseBody().write(responseBytes);
            exchange.close();
        });
        server.start();

        try {
            ShopAssistantService service = new ShopAssistantService(
                    new ObjectMapper().findAndRegisterModules(), analyticsService, debtService, inventoryService,
                    branchRepository, transferService, securityUtils);
            ReflectionTestUtils.setField(service, "apiKey", "test-key");
            ReflectionTestUtils.setField(service, "endpoint",
                    java.net.URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/chat/completions"));

            var answer = service.ask("What sold most this week in Douala?");

            assertEquals("Brake pads sold 12 units in Douala.", answer.getAnswer());
            assertEquals(1, answer.getSources().size());
            assertEquals("top_products", answer.getSources().get(0).getTool());
            Map<?, ?> sourceData = (Map<?, ?>) answer.getSources().get(0).getData();
            assertTrue(sourceData.toString().contains("quantitySold=12"));
            assertEquals(2, requestCount.get());
            assertTrue(requestBodies.get(1).contains("quantitySold"));
            verify(analyticsService).getTopProducts(any(LocalDateTime.class), any(LocalDateTime.class),
                    eq(Integer.MAX_VALUE), eq(5L));
        } finally {
            server.stop(0);
        }
    }
}
