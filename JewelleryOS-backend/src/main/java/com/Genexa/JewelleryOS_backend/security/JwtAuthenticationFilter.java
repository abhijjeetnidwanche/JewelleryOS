package com.Genexa.JewelleryOS_backend.security;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String ATTR_AUTH_ERROR_CODE = "jewelleryos.auth.errorCode";
    public static final String ATTR_AUTH_ERROR_MESSAGE = "jewelleryos.auth.errorMessage";

    private final JwtService jwtService;

    public JwtAuthenticationFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7).trim();
            if (!token.isEmpty()) {
                try {
                    TenantPrincipal principal = jwtService.parseToken(token);
                    var auth = new UsernamePasswordAuthenticationToken(
                        principal,
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + principal.role()))
                    );
                    SecurityContextHolder.getContext().setAuthentication(auth);
                } catch (ExpiredJwtException ex) {
                    SecurityContextHolder.clearContext();
                    request.setAttribute(ATTR_AUTH_ERROR_CODE, "TOKEN_EXPIRED");
                    request.setAttribute(ATTR_AUTH_ERROR_MESSAGE, "Your session has expired. Please sign in again.");
                } catch (JwtException | IllegalArgumentException ex) {
                    SecurityContextHolder.clearContext();
                    request.setAttribute(ATTR_AUTH_ERROR_CODE, "INVALID_TOKEN");
                    request.setAttribute(ATTR_AUTH_ERROR_MESSAGE, "Invalid authentication token. Please sign in again.");
                }
            }
        }
        filterChain.doFilter(request, response);
    }
}
