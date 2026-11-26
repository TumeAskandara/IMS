package com.ims.security;

import com.ims.entity.Company;
import com.ims.repository.CompanyRepository;
import com.ims.tenant.TenantContext;
import com.ims.util.JwtUtil;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.security.SignatureException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Authenticates the JWT and, in the same step, activates the company (tenant) the token was
 * issued for, so that every database access made while handling the request is confined to
 * that company's data. The company is always cleared again when the request ends.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final UserDetailsService userDetailsService;
    private final CompanyRepository companyRepository;

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {

        try {
            authenticate(request);
            filterChain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }

    private void authenticate(HttpServletRequest request) {
        final String authHeader = request.getHeader("Authorization");

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return;
        }

        try {
            final String jwt = authHeader.substring(7);
            final String username = jwtUtil.extractUsername(jwt);
            final Long companyId = jwtUtil.extractCompanyId(jwt);

            if (companyId == null) {
                // Token without a company (issued by the old single-company version)
                log.warn("JWT without company claim rejected");
                request.setAttribute("invalid", true);
                return;
            }

            Company company = companyRepository.findById(companyId).orElse(null);
            if (company == null || !Boolean.TRUE.equals(company.getIsActive())) {
                log.warn("JWT rejected: company {} is unknown or disabled", companyId);
                request.setAttribute("company-disabled", true);
                return;
            }

            // Must be set BEFORE the user is loaded: Hibernate reads it when a session opens.
            TenantContext.set(companyId);

            if (username != null && SecurityContextHolder.getContext().getAuthentication() == null) {
                UserDetails userDetails = this.userDetailsService.loadUserByUsername(username);

                if (jwtUtil.validateToken(jwt, userDetails)) {
                    UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
                            userDetails,
                            null,
                            userDetails.getAuthorities()
                    );
                    authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authToken);
                }
            }
        } catch (ExpiredJwtException e) {
            log.error("JWT token is expired: {}", e.getMessage());
            request.setAttribute("expired", true);
        } catch (MalformedJwtException e) {
            log.error("Invalid JWT token: {}", e.getMessage());
            request.setAttribute("invalid", true);
        } catch (SignatureException e) {
            log.error("JWT signature validation failed: {}", e.getMessage());
            request.setAttribute("invalid", true);
        } catch (Exception e) {
            log.error("Cannot set user authentication: {}", e.getMessage());
            request.setAttribute("invalid", true);
        }
    }
}
