package com.Genexa.JewelleryOS_backend.security;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import com.Genexa.JewelleryOS_backend.common.ResourceNotFoundException;
import com.Genexa.JewelleryOS_backend.organization.Branch;
import com.Genexa.JewelleryOS_backend.organization.BranchRepository;
import com.Genexa.JewelleryOS_backend.organization.Organization;
import com.Genexa.JewelleryOS_backend.organization.OrganizationRepository;
import com.Genexa.JewelleryOS_backend.organization.User;
import com.Genexa.JewelleryOS_backend.organization.UserRepository;
import com.Genexa.JewelleryOS_backend.security.AuthDtos.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final BranchRepository branchRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(
        UserRepository userRepository,
        OrganizationRepository organizationRepository,
        BranchRepository branchRepository,
        PasswordEncoder passwordEncoder,
        JwtService jwtService
    ) {
        this.userRepository = userRepository;
        this.organizationRepository = organizationRepository;
        this.branchRepository = branchRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByUsernameAndActiveTrue(request.username().trim())
            .orElseThrow(() -> new BusinessException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid username or password"));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid username or password");
        }

        Organization org = organizationRepository.findByIdAndActiveTrue(user.getOrganizationId())
            .orElseThrow(() -> new BusinessException(HttpStatus.FORBIDDEN, "ORG_INACTIVE", "Organization is inactive"));

        Branch branch = branchRepository.findByIdAndOrganizationIdAndActiveTrue(user.getBranchId(), org.getId())
            .orElseThrow(() -> new BusinessException(HttpStatus.FORBIDDEN, "BRANCH_INACTIVE", "Branch is inactive"));

        TenantPrincipal principal = new TenantPrincipal(
            user.getId(),
            user.getUsername(),
            user.getFullName(),
            org.getId(),
            branch.getId(),
            user.getRole()
        );

        String token = jwtService.generateToken(principal);
        return new AuthResponse(token, "Bearer", toUserInfo(user, org, branch));
    }

    @Transactional(readOnly = true)
    public UserInfo currentUser(TenantPrincipal principal) {
        User user = userRepository.findByUsernameAndActiveTrue(principal.username())
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Organization org = organizationRepository.findByIdAndActiveTrue(principal.organizationId())
            .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
        Branch branch = branchRepository.findByIdAndOrganizationIdAndActiveTrue(principal.branchId(), org.getId())
            .orElseThrow(() -> new ResourceNotFoundException("Branch not found"));
        return toUserInfo(user, org, branch);
    }

    public static TenantPrincipal requirePrincipal() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof TenantPrincipal principal) {
            return principal;
        }
        throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication required. Please sign in.");
    }

    private UserInfo toUserInfo(User user, Organization org, Branch branch) {
        return new UserInfo(
            user.getId(),
            user.getUsername(),
            user.getFullName(),
            user.getRole(),
            org.getId(),
            branch.getId(),
            new OrganizationSummary(
                org.getId(),
                org.getName(),
                org.getLegalName(),
                org.getGstin(),
                org.getPhone(),
                org.getEmail(),
                org.getAddress(),
                branch.getName(),
                org.getGstRatePct()
            )
        );
    }
}
