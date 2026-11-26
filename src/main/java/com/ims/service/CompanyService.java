package com.ims.service;

import com.ims.dto.request.CompanyCreateRequest;
import com.ims.dto.request.CompanyLimitsRequest;
import com.ims.dto.request.CompanySettingsRequest;
import com.ims.dto.response.CompanyResponse;
import com.ims.entity.Branch;
import com.ims.entity.Company;
import com.ims.entity.User;
import com.ims.enums.Role;
import com.ims.exception.BadRequestException;
import com.ims.exception.ResourceNotFoundException;
import com.ims.repository.BranchRepository;
import com.ims.repository.CompanyRepository;
import com.ims.repository.UserRepository;
import com.ims.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.Locale;

/**
 * Company (tenant) lifecycle: onboarding, settings, licence limits, activation.
 *
 * <p>Hibernate fixes the company of a session when the session is opened, so work that has to
 * happen <em>inside another company</em> (creating its first branch and administrator, counting
 * its users, resetting a password) runs in a fresh transaction opened after switching
 * {@link TenantContext}. For that reason this class is intentionally not {@code @Transactional}
 * itself.</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CompanyService {

    /** Code of the built-in company that holds the platform owner's own accounts. */
    public static final String PLATFORM_COMPANY_CODE = "platform";

    private final CompanyRepository companyRepository;
    private final BranchRepository branchRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final PlatformTransactionManager transactionManager;

    private TransactionTemplate newTransaction() {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return template;
    }

    // ------------------------------------------------------------------------------------
    // Platform owner operations
    // ------------------------------------------------------------------------------------

    /**
     * Onboards a new company: registers it, gives it a "HQ" branch and creates its first
     * administrator. If the second step fails the company registration is rolled back by hand,
     * because the two steps necessarily run in different transactions.
     */
    public CompanyResponse createCompany(CompanyCreateRequest request) {
        String code = normalizeCode(request.getCode());

        if (PLATFORM_COMPANY_CODE.equals(code)) {
            throw new BadRequestException("Company code '" + code + "' is reserved");
        }
        if (companyRepository.existsByCodeIgnoreCase(code)) {
            throw new BadRequestException("Company with code '" + code + "' already exists");
        }

        Company company = newTransaction().execute(status -> companyRepository.save(Company.builder()
                .code(code)
                .name(request.getName())
                .email(request.getEmail())
                .phoneNumber(request.getPhoneNumber())
                .address(request.getAddress())
                .city(request.getCity())
                .country(request.getCountry())
                .currency(orDefault(request.getCurrency(), "XAF"))
                .timezone(orDefault(request.getTimezone(), "Africa/Douala"))
                .defaultTaxRate(request.getDefaultTaxRate() != null ? request.getDefaultTaxRate() : BigDecimal.ZERO)
                .invoicePrefix(blankToNull(request.getInvoicePrefix()))
                .maxBranches(request.getMaxBranches())
                .maxUsers(request.getMaxUsers())
                .isActive(true)
                .isPlatform(false)
                .build()));

        try {
            TenantContext.runAs(company.getId(), () -> newTransaction().executeWithoutResult(status -> {
                Branch headOffice = branchRepository.save(Branch.builder()
                        .code("HQ")
                        .name("Head Office")
                        .address(request.getAddress())
                        .phoneNumber(request.getPhoneNumber())
                        .city(request.getCity())
                        .country(request.getCountry())
                        .isActive(true)
                        .build());

                userRepository.save(User.builder()
                        .username(request.getAdminUsername())
                        .password(passwordEncoder.encode(request.getAdminPassword()))
                        .fullName(request.getAdminFullName())
                        .email(blankToNull(request.getAdminEmail()))
                        .role(Role.ADMIN)
                        .branch(headOffice)
                        .isActive(true)
                        .build());
            }));
        } catch (RuntimeException ex) {
            log.error("Onboarding of company '{}' failed, removing its registration", code, ex);
            companyRepository.deleteById(company.getId());
            throw ex;
        }

        log.info("Company '{}' (id {}) created", company.getCode(), company.getId());
        return CompanyResponse.from(company, 1L, 1L);
    }

    public Page<CompanyResponse> listCompanies(Pageable pageable) {
        return companyRepository.findByIsPlatformFalse(pageable).map(CompanyResponse::from);
    }

    public CompanyResponse getCompanyWithUsage(Long companyId) {
        Company company = findCompany(companyId);
        long[] usage = TenantContext.callAs(companyId, () -> newTransaction().execute(status ->
                new long[]{branchRepository.countByIsDeletedFalse(), userRepository.countByIsDeletedFalse()}));
        return CompanyResponse.from(company, usage[0], usage[1]);
    }

    public CompanyResponse updateLimits(Long companyId, CompanyLimitsRequest request) {
        Company company = findCompany(companyId);
        company.setMaxBranches(request.getMaxBranches());
        company.setMaxUsers(request.getMaxUsers());
        return CompanyResponse.from(companyRepository.save(company));
    }

    public CompanyResponse setActive(Long companyId, boolean active) {
        Company company = findCompany(companyId);
        if (Boolean.TRUE.equals(company.getIsPlatform()) && !active) {
            throw new BadRequestException("The platform company cannot be disabled");
        }
        company.setIsActive(active);
        return CompanyResponse.from(companyRepository.save(company));
    }

    /** Lets the platform owner help a company whose administrator lost their password. */
    public void resetUserPassword(Long companyId, String username, String newPassword) {
        findCompany(companyId);
        TenantContext.runAs(companyId, () -> newTransaction().executeWithoutResult(status -> {
            User user = userRepository.findByUsername(username)
                    .orElseThrow(() -> new ResourceNotFoundException("User", "username", username));
            user.setPassword(passwordEncoder.encode(newPassword));
            userRepository.save(user);
        }));
    }

    // ------------------------------------------------------------------------------------
    // Operations available inside a company (current company from the request's token)
    // ------------------------------------------------------------------------------------

    public CompanyResponse getCurrentCompany() {
        return getCompanyWithUsage(TenantContext.require());
    }

    public CompanyResponse updateSettings(Long companyId, CompanySettingsRequest request) {
        Company company = findCompany(companyId);
        company.setName(request.getName());
        company.setEmail(request.getEmail());
        company.setPhoneNumber(request.getPhoneNumber());
        company.setAddress(request.getAddress());
        company.setCity(request.getCity());
        company.setCountry(request.getCountry());
        company.setCurrency(request.getCurrency());
        company.setTimezone(request.getTimezone());
        company.setDefaultTaxRate(request.getDefaultTaxRate() != null ? request.getDefaultTaxRate() : BigDecimal.ZERO);
        company.setInvoicePrefix(blankToNull(request.getInvoicePrefix()));
        company.setLogoUrl(request.getLogoUrl());
        return CompanyResponse.from(companyRepository.save(company));
    }

    // ------------------------------------------------------------------------------------

    private Company findCompany(Long companyId) {
        return companyRepository.findById(companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Company", "id", companyId));
    }

    private static String normalizeCode(String code) {
        return code.trim().toLowerCase(Locale.ROOT);
    }

    private static String orDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
