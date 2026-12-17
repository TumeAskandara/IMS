package com.ims.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ims.dto.analytics.ProductPerformanceDTO;
import com.ims.entity.Branch;
import com.ims.entity.BranchInventory;
import com.ims.entity.Product;
import com.ims.repository.*;
import com.ims.util.SecurityUtils;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AiOperationsServiceTest {

    @Test
    void forecastUsesEightWeeksOfSalesAndConfiguredCoverage() {
        AnalyticsService analyticsService = mock(AnalyticsService.class);
        BranchRepository branchRepository = mock(BranchRepository.class);
        BranchInventoryRepository inventoryRepository = mock(BranchInventoryRepository.class);
        SecurityUtils securityUtils = mock(SecurityUtils.class);
        Branch branch = Branch.builder().id(8L).name("Douala").code("DLA").build();
        Product product = Product.builder().id(12L).sku("BP-01").name("Brake pads").build();
        BranchInventory inventory = BranchInventory.builder()
                .branch(branch).product(product).quantityAvailable(10).build();

        when(securityUtils.resolveBranchId(8L)).thenReturn(8L);
        when(branchRepository.findById(8L)).thenReturn(Optional.of(branch));
        when(inventoryRepository.findByBranchId(8L)).thenReturn(List.of(inventory));
        when(analyticsService.getTopProducts(any(), any(), eq(Integer.MAX_VALUE), eq(8L)))
                .thenReturn(List.of(ProductPerformanceDTO.builder()
                        .productId(12L).productName("Brake pads").quantitySold(56).build()));

        AiOperationsService service = service(analyticsService, branchRepository, inventoryRepository, securityUtils);
        ReflectionTestUtils.setField(service, "defaultLeadDays", 7);
        ReflectionTestUtils.setField(service, "safetyDays", 7);

        var forecast = service.forecast(8L).get(0);

        assertEquals(1.0, forecast.get("averageUnitsPerDay"));
        assertEquals(10L, forecast.get("estimatedDaysUntilStockout"));
        assertEquals(4, forecast.get("suggestedReorderQuantity"));
        assertTrue(forecast.get("method").toString().contains("56-day"));
    }

    @Test
    void imageExtractionUsesConfiguredVisionModelAndSendsUploadedImage() throws Exception {
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/chat/completions", exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] response = """
                    {"choices":[{"message":{"content":"{\\"supplierName\\":null,\\"items\\":[]}"},"finish_reason":"stop"}]}
                    """.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        try {
            ShopAssistantService assistant = new ShopAssistantService(
                    new ObjectMapper(), mock(AnalyticsService.class), mock(DebtService.class),
                    mock(InventoryService.class), mock(BranchRepository.class),
                    mock(TransferService.class), mock(SecurityUtils.class));
            ReflectionTestUtils.setField(assistant, "apiKey", "test-key");
            ReflectionTestUtils.setField(assistant, "visionModel", "test-vision-model");
            ReflectionTestUtils.setField(assistant, "endpoint",
                    java.net.URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/chat/completions"));

            String result = assistant.analyzeImage("image/png", new byte[]{1, 2, 3}, "Extract the invoice.");

            assertTrue(result.contains("supplierName"));
            assertTrue(requestBody.get().contains("test-vision-model"));
            assertTrue(requestBody.get().contains("data:image/png;base64,AQID"));
        } finally {
            server.stop(0);
        }
    }

    private AiOperationsService service(AnalyticsService analyticsService,
                                       BranchRepository branchRepository,
                                       BranchInventoryRepository inventoryRepository,
                                       SecurityUtils securityUtils) {
        return new AiOperationsService(
                mock(ShopAssistantService.class),
                analyticsService,
                mock(InventoryService.class),
                mock(DebtService.class),
                mock(SaleRepository.class),
                mock(StockMovementRepository.class),
                branchRepository,
                inventoryRepository,
                mock(ProductRepository.class),
                mock(SupplierRepository.class),
                mock(TransferService.class),
                securityUtils,
                new ObjectMapper(),
                mock(CompanyRepository.class));
    }
}
