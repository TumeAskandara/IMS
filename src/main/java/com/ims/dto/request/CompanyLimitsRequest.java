package com.ims.dto.request;

import jakarta.validation.constraints.Min;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Licence limits for a company. A null value means unlimited. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CompanyLimitsRequest {

    @Min(value = 1, message = "maxBranches must be at least 1")
    private Integer maxBranches;

    @Min(value = 1, message = "maxUsers must be at least 1")
    private Integer maxUsers;
}
