package com.ims.dto.response;

import com.ims.entity.Company;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CompanyResponse {

    private Long id;
    private String code;
    private String name;
    private String email;
    private String phoneNumber;
    private String address;
    private String city;
    private String country;
    private String currency;
    private String timezone;
    private BigDecimal defaultTaxRate;
    private String invoicePrefix;
    private String logoUrl;
    private Integer maxBranches;
    private Integer maxUsers;
    private Boolean isActive;
    private LocalDateTime createdAt;

    /** Current usage; null when not computed (e.g. in list views). */
    private Long branchCount;
    private Long userCount;

    public static CompanyResponse from(Company c, Long branchCount, Long userCount) {
        return CompanyResponse.builder()
                .id(c.getId())
                .code(c.getCode())
                .name(c.getName())
                .email(c.getEmail())
                .phoneNumber(c.getPhoneNumber())
                .address(c.getAddress())
                .city(c.getCity())
                .country(c.getCountry())
                .currency(c.getCurrency())
                .timezone(c.getTimezone())
                .defaultTaxRate(c.getDefaultTaxRate())
                .invoicePrefix(c.getInvoicePrefix())
                .logoUrl(c.getLogoUrl())
                .maxBranches(c.getMaxBranches())
                .maxUsers(c.getMaxUsers())
                .isActive(c.getIsActive())
                .createdAt(c.getCreatedAt())
                .branchCount(branchCount)
                .userCount(userCount)
                .build();
    }

    public static CompanyResponse from(Company c) {
        return from(c, null, null);
    }
}
