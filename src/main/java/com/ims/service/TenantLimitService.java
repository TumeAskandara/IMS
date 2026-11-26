package com.ims.service;

import com.ims.entity.Company;
import com.ims.enums.Role;
import com.ims.exception.BadRequestException;
import com.ims.exception.ResourceNotFoundException;
import com.ims.repository.BranchRepository;
import com.ims.repository.CompanyRepository;
import com.ims.repository.UserRepository;
import com.ims.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Enforces the per-company licence limits and the platform/company role boundary.
 * Always works on the company active in the current request.
 */
@Service
@RequiredArgsConstructor
public class TenantLimitService {

    private final CompanyRepository companyRepository;
    private final BranchRepository branchRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public Company currentCompany() {
        Long companyId = TenantContext.require();
        return companyRepository.findById(companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Company", "id", companyId));
    }

    @Transactional(readOnly = true)
    public void assertCanAddBranch() {
        Company company = currentCompany();
        Integer max = company.getMaxBranches();
        if (max != null && branchRepository.countByIsDeletedFalse() >= max) {
            throw new BadRequestException(
                    "Branch limit reached: your licence allows " + max + " branch(es). Contact your provider to upgrade.");
        }
    }

    @Transactional(readOnly = true)
    public void assertCanAddUser() {
        Company company = currentCompany();
        Integer max = company.getMaxUsers();
        if (max != null && userRepository.countByIsDeletedFalse() >= max) {
            throw new BadRequestException(
                    "User limit reached: your licence allows " + max + " user(s). Contact your provider to upgrade.");
        }
    }

    /** SUPER_ADMIN accounts may only exist inside the built-in platform company. */
    @Transactional(readOnly = true)
    public void assertRoleAllowed(Role role) {
        if (role == Role.SUPER_ADMIN && !Boolean.TRUE.equals(currentCompany().getIsPlatform())) {
            throw new BadRequestException("Role SUPER_ADMIN cannot be assigned to company users");
        }
    }
}
