package com.ims.dto.request;

import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/** Everything the platform owner supplies to onboard a new company. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CompanyCreateRequest {

    @NotBlank(message = "Company code is required")
    @Pattern(regexp = "^[a-zA-Z0-9][a-zA-Z0-9-]{1,29}$",
            message = "Company code must be 2-30 characters: letters, digits and dashes")
    private String code;

    @NotBlank(message = "Company name is required")
    @Size(max = 150)
    private String name;

    @Email(message = "Invalid email format")
    private String email;

    @Size(max = 20)
    private String phoneNumber;

    @Size(max = 200)
    private String address;

    @Size(max = 100)
    private String city;

    @Size(max = 50)
    private String country;

    @Size(max = 10)
    private String currency = "XAF";

    @Size(max = 50)
    private String timezone = "Africa/Douala";

    @DecimalMin("0.00")
    @DecimalMax("100.00")
    private BigDecimal defaultTaxRate = BigDecimal.ZERO;

    @Size(max = 10)
    private String invoicePrefix;

    @Min(1)
    private Integer maxBranches;

    @Min(1)
    private Integer maxUsers;

    // ---- First administrator of the new company ----------------------------------------

    @NotBlank(message = "Admin username is required")
    @Size(max = 50)
    private String adminUsername;

    @NotBlank(message = "Admin password is required")
    @Size(min = 8, max = 100, message = "Admin password must be at least 8 characters")
    private String adminPassword;

    @NotBlank(message = "Admin full name is required")
    @Size(max = 100)
    private String adminFullName;

    @Email(message = "Invalid email format")
    private String adminEmail;
}
