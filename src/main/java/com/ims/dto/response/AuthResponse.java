package com.ims.dto.response;

import com.ims.enums.Role;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthResponse {

    private String accessToken;
    @Builder.Default
    private String tokenType = "Bearer";
    private Long userId;
    private String username;
    private String fullName;
    private Role role;
    private Long branchId;
    private String branchName;

    // Company the user signed in to, with the settings a front-end needs right away
    private Long companyId;
    private String companyCode;
    private String companyName;
    private String currency;
    private String timezone;
    private BigDecimal defaultTaxRate;
}
