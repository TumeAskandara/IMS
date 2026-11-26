package com.ims.service;

import com.ims.dto.request.LoginRequest;
import com.ims.dto.response.AuthResponse;
import com.ims.entity.Company;
import com.ims.entity.User;
import com.ims.repository.CompanyRepository;
import com.ims.repository.UserRepository;
import com.ims.tenant.TenantContext;
import com.ims.util.JwtUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final UserDetailsService userDetailsService;
    private final JwtUtil jwtUtil;
    private final UserRepository userRepository;
    private final CompanyRepository companyRepository;

    /**
     * Not {@code @Transactional} on purpose: the company must be activated before the first
     * database session that reads users is opened, so each lookup below runs in its own
     * transaction started after {@link TenantContext#set(Long)}.
     */
    public AuthResponse login(LoginRequest request) {
        // Same message for "no such company" and "wrong password" so company codes cannot be probed.
        Company company = companyRepository.findByCodeIgnoreCase(request.getCompanyCode().trim())
                .orElseThrow(() -> new BadCredentialsException("Invalid company, username or password"));

        if (!Boolean.TRUE.equals(company.getIsActive())) {
            throw new DisabledException("Company account is disabled");
        }

        try {
            TenantContext.set(company.getId());

            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            request.getUsername(),
                            request.getPassword()
                    )
            );

            final UserDetails userDetails = userDetailsService.loadUserByUsername(request.getUsername());
            final String accessToken = jwtUtil.generateAccessToken(userDetails, company.getId());

            User user = userRepository.findByUsername(request.getUsername())
                    .orElseThrow(() -> new RuntimeException("User not found"));

            return AuthResponse.builder()
                    .accessToken(accessToken)
                    .userId(user.getId())
                    .username(user.getUsername())
                    .fullName(user.getFullName())
                    .role(user.getRole())
                    .branchId(user.getBranch() != null ? user.getBranch().getId() : null)
                    .branchName(user.getBranch() != null ? user.getBranch().getName() : null)
                    .companyId(company.getId())
                    .companyCode(company.getCode())
                    .companyName(company.getName())
                    .currency(company.getCurrency())
                    .timezone(company.getTimezone())
                    .defaultTaxRate(company.getDefaultTaxRate())
                    .build();
        } finally {
            TenantContext.clear();
        }
    }
}
