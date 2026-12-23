package com.civrs.security;

import java.util.Collection;
import java.util.Set;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;


public class LoginUser implements UserDetails {
    private final Long id;
    private final String account;
    private final String passwordHash;
    private final String name;
    private final Set<String> roles;
    private final boolean active;

    public LoginUser(Long id, String account, String passwordHash, String name, Set<String> roles, boolean active) {
        this.id = id; this.account = account; this.passwordHash = passwordHash; this.name = name; this.roles = roles; this.active = active;
    }
    public Long getId() { return id; }
    public String getName() { return name; }
    public Set<String> getRoles() { return roles; }
    @Override public Collection<? extends GrantedAuthority> getAuthorities() {
        return roles.stream().map(r -> new SimpleGrantedAuthority("ROLE_" + r)).toList();
    }
    @Override public String getPassword() { return passwordHash; }
    @Override public String getUsername() { return account; }
    @Override public boolean isAccountNonExpired() { return true; }
    @Override public boolean isAccountNonLocked() { return true; }
    @Override public boolean isCredentialsNonExpired() { return true; }
    @Override public boolean isEnabled() { return active; }
}

