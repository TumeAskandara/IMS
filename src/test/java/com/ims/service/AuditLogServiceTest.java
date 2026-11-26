package com.ims.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ims.entity.AuditLog;
import com.ims.entity.User;
import com.ims.repository.AuditLogRepository;
import com.ims.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuditLogServiceTest {

    @Mock
    private AuditLogRepository auditLogRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ObjectMapper objectMapper;

    @InjectMocks
    private AuditLogService auditLogService;

    private User user;

    @BeforeEach
    void setUp() {
        user = User.builder()
                .id(1L)
                .username("admin1")
                .fullName("Admin User")
                .build();
    }

    private void mockSecurityContext(String username) {
        Authentication auth = mock(Authentication.class);
        SecurityContext secCtx = mock(SecurityContext.class);
        when(secCtx.getAuthentication()).thenReturn(auth);
        when(auth.isAuthenticated()).thenReturn(true);
        when(auth.getName()).thenReturn(username);
        SecurityContextHolder.setContext(secCtx);
    }

    @Test
    @DisplayName("Should log create action")
    void shouldLogCreateAction() throws Exception {
        mockSecurityContext("admin1");
        when(userRepository.findByUsername("admin1")).thenReturn(Optional.of(user));
        when(objectMapper.writeValueAsString(any())).thenReturn("{\"sku\":\"BRK-001\"}");

        auditLogService.logCreate("Product", 1L, Map.of("sku", "BRK-001"));

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());

        AuditLog savedLog = captor.getValue();
        assertThat(savedLog.getEntityType()).isEqualTo("Product");
        assertThat(savedLog.getEntityId()).isEqualTo(1L);
        assertThat(savedLog.getAction()).isEqualTo("CREATE");
        assertThat(savedLog.getUser()).isEqualTo(user);
        assertThat(savedLog.getOldValues()).isNull();
        assertThat(savedLog.getNewValues()).isNotNull();
    }

    @Test
    @DisplayName("Should log update action with old and new values")
    void shouldLogUpdateAction() throws Exception {
        mockSecurityContext("admin1");
        when(userRepository.findByUsername("admin1")).thenReturn(Optional.of(user));
        when(objectMapper.writeValueAsString(any())).thenReturn("{\"name\":\"value\"}");

        auditLogService.logUpdate("Product", 1L,
                Map.of("name", "Old Name"),
                Map.of("name", "New Name"));

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());

        AuditLog savedLog = captor.getValue();
        assertThat(savedLog.getAction()).isEqualTo("UPDATE");
        assertThat(savedLog.getOldValues()).isNotNull();
        assertThat(savedLog.getNewValues()).isNotNull();
    }

    @Test
    @DisplayName("Should log delete action")
    void shouldLogDeleteAction() throws Exception {
        mockSecurityContext("admin1");
        when(userRepository.findByUsername("admin1")).thenReturn(Optional.of(user));
        when(objectMapper.writeValueAsString(any())).thenReturn("{\"sku\":\"BRK-001\"}");

        auditLogService.logDelete("Product", 1L, Map.of("sku", "BRK-001"));

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());

        AuditLog savedLog = captor.getValue();
        assertThat(savedLog.getAction()).isEqualTo("DELETE");
        assertThat(savedLog.getOldValues()).isNotNull();
        assertThat(savedLog.getNewValues()).isNull();
    }

    @Test
    @DisplayName("Should log custom action")
    void shouldLogCustomAction() {
        mockSecurityContext("admin1");
        when(userRepository.findByUsername("admin1")).thenReturn(Optional.of(user));

        auditLogService.logAction("Inventory", 1L, "STOCK_ADJUSTMENT",
                "Product: Brake Pads, Qty: 10");

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());

        AuditLog savedLog = captor.getValue();
        assertThat(savedLog.getAction()).isEqualTo("STOCK_ADJUSTMENT");
        assertThat(savedLog.getNewValues()).isEqualTo("Product: Brake Pads, Qty: 10");
    }

    @Test
    @DisplayName("Should handle anonymous user gracefully")
    void shouldHandleAnonymousUser() {
        Authentication auth = mock(Authentication.class);
        SecurityContext secCtx = mock(SecurityContext.class);
        when(secCtx.getAuthentication()).thenReturn(auth);
        when(auth.isAuthenticated()).thenReturn(true);
        when(auth.getName()).thenReturn("anonymousUser");
        SecurityContextHolder.setContext(secCtx);

        auditLogService.logAction("System", 1L, "TEST", "Test action");

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());

        assertThat(captor.getValue().getUser()).isNull();
    }

    @Test
    @DisplayName("Should not throw when audit log save fails")
    void shouldNotThrowWhenSaveFails() {
        mockSecurityContext("admin1");
        when(userRepository.findByUsername("admin1")).thenReturn(Optional.of(user));
        when(auditLogRepository.save(any())).thenThrow(new RuntimeException("DB error"));

        // Should not throw - audit log failure should be silently logged
        assertThatCode(() -> auditLogService.logAction("Product", 1L, "CREATE", "test"))
                .doesNotThrowAnyException();
    }
}
