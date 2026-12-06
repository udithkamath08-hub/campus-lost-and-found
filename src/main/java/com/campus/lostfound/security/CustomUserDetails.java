package com.campus.lostfound.security;

import com.campus.lostfound.model.AccountApprovalStatus;
import com.campus.lostfound.model.Role;
import com.campus.lostfound.model.User;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

public class CustomUserDetails implements UserDetails {

    private final String id;
    private final String name;
    private final String email;
    private final String password;
    private final Role role;
    private final boolean accountActive;
    private final boolean emailVerified;
    private final AccountApprovalStatus approvalStatus;

    public CustomUserDetails(User user) {
        this.id = user.getId();
        this.name = user.getName();
        this.email = user.getEmail();
        this.password = user.getPassword();
        this.role = user.getRole();
        this.accountActive = user.isEnabled();
        this.emailVerified = user.isEmailVerified();
        this.approvalStatus = user.getApprovalStatus() != null
                ? user.getApprovalStatus()
                : AccountApprovalStatus.APPROVED;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public Role getRole() {
        return role;
    }

    public boolean isAccountActive() {
        return accountActive;
    }

    public boolean isEmailVerified() {
        return emailVerified;
    }

    public AccountApprovalStatus getApprovalStatus() {
        return approvalStatus;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        if (!accountActive || approvalStatus != AccountApprovalStatus.APPROVED) {
            return false;
        }
        // Admin and Campus Security are provisioned directly and never use public self-signup OTP
        if (role == Role.ADMIN || role == Role.CAMPUS_SECURITY) {
            return true;
        }
        return emailVerified;
    }
}
