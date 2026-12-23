package com.Genexa.JewelleryOS_backend.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.InetAddress;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Local-development-only authentication filter.
 * Injects a default TenantPrincipal ONLY when:
 * 1. The "local-dev" Spring profile is active (and "prod" is not active),
 * 2. app.security.dev-bypass-enabled=true, and
 * 3. The request originates from a local loopback address.
 */
@Component
public class LocalDevAuthFilter extends OncePerRequestFilter {

    private final boolean localDevBypassActive;
    private final TenantPrincipal defaultPrincipal;

    public LocalDevAuthFilter(
        Environment environment,
        @Value("${app.security.dev-bypass-enabled:false}") boolean devBypassEnabled,
        @Value("${app.security.dev-bypass-user-id:1}") Long userId,
        @Value("${app.security.dev-bypass-username:admin}") String username,
        @Value("${app.security.dev-bypass-full-name:Showroom Admin}") String fullName,
        @Value("${app.security.dev-bypass-org-id:1}") Long orgId,
        @Value("${app.security.dev-bypass-branch-id:1}") Long branchId,
        @Value("${app.security.dev-bypass-role:ADMIN}") String role
    ) {
        this.localDevBypassActive = devBypassEnabled
            && environment.acceptsProfiles(Profiles.of("local-dev"))
            && !environment.acceptsProfiles(Profiles.of("prod"));
        this.defaultPrincipal = new TenantPrincipal(userId, username, fullName, orgId, branchId, role);
    }

    public boolean isLocalDevBypassActive() {
        return localDevBypassActive;
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {
        if (localDevBypassActive
            && SecurityContextHolder.getContext().getAuthentication() == null
            && isLoopbackRequest(request)) {
            var auth = new UsernamePasswordAuthenticationToken(
                defaultPrincipal,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_" + defaultPrincipal.role()))
            );
            SecurityContextHolder.getContext().setAuthentication(auth);
        }
        filterChain.doFilter(request, response);
    }

    private static boolean isLoopbackRequest(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        if (remoteAddr == null || remoteAddr.isBlank()) {
            return false;
        }
        try {
            return InetAddress.getByName(remoteAddr).isLoopbackAddress();
        } catch (Exception ex) {
            return false;
        }
    }
}
