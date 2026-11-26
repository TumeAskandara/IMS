package com.ims.dto.request;

import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/** Settings a company administrator may change for their own company. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CompanySettingsRequest {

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

    @NotBlank(message = "Currency is required")
    @Size(max = 10)
    private String currency;

    @NotBlank(message = "Timezone is required")
    @Size(max = 50)
    private String timezone;

    @DecimalMin(value = "0.00", message = "Tax rate cannot be negative")
    @DecimalMax(value = "100.00", message = "Tax rate cannot exceed 100")
    private BigDecimal defaultTaxRate = BigDecimal.ZERO;

    @Size(max = 10, message = "Invoice prefix can have at most 10 characters")
    private String invoicePrefix;

    private String logoUrl;
}
