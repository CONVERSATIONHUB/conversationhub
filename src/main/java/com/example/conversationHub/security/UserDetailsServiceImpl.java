package com.example.conversationHub.security;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.repository.AppUserRepository;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.authentication.LockedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class UserDetailsServiceImpl implements UserDetailsService {

    private final AppUserRepository userRepository;
    private final com.example.conversationHub.service.AuthenticationRateLimiter rateLimiter;
    private final RequestSourceResolver sourceResolver;
    private final com.example.conversationHub.config.IdentityVerificationProperties verificationProperties;

    public UserDetailsServiceImpl(AppUserRepository userRepository,
                                  com.example.conversationHub.service.AuthenticationRateLimiter rateLimiter,
                                  RequestSourceResolver sourceResolver,
                                  com.example.conversationHub.config.IdentityVerificationProperties verificationProperties) {
        this.userRepository = userRepository;
        this.rateLimiter = rateLimiter;
        this.sourceResolver = sourceResolver;
        this.verificationProperties = verificationProperties;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        String source = sourceResolver.currentSource();
        long retry = rateLimiter.loginRetryAfter(username, source);
        if (retry > 0) throw new LockedException("Login rate limit reached; retry after " + retry + " seconds");
        retry = rateLimiter.recordLoginAttempt(username, source);
        if (retry > 0) throw new LockedException("Login rate limit reached; retry after " + retry + " seconds");
        Optional<AppUser> found = userRepository.findByPhone(username);
        if (found.isEmpty()) {
            found = userRepository.findByEmail(username);
        }

        AppUser user = found.orElseThrow(() ->
                new UsernameNotFoundException("No account found for: " + username));

        AccountType accountType = user.getAccountType();
        if (accountType == null) {
            throw new UsernameNotFoundException("Account has no platform account type");
        }
        String authority = "ROLE_" + accountType.name();

        // External identity verification can be disabled by server configuration.
        // When disabled, account ownership verification is not required for login,
        // but inactive accounts and legacy institutional-provider identities remain blocked.
        boolean blockedByVerification = verificationProperties.isEnabled() && !user.isVerified();
        return User.withUsername(username)
                .password(user.getPasswordHash())
                .authorities(AuthorityUtils.createAuthorityList(authority))
                .disabled(!user.isActive() || blockedByVerification
                        || accountType == AccountType.INSTITUTIONAL_PROVIDER)
                .build();
    }
}
