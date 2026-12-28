package com.example.conversationHub.service;

import com.example.conversationHub.domain.AppRole;
import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.Institution;
import com.example.conversationHub.domain.LanguagePreference;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.LanguageCode;
import com.example.conversationHub.repository.AppRoleRepository;
import com.example.conversationHub.repository.AppUserRepository;
import com.example.conversationHub.repository.LanguagePreferenceRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    private final AppUserRepository userRepository;
    private final AppRoleRepository roleRepository;
    private final LanguagePreferenceRepository languagePreferenceRepository;
    private final PasswordEncoder passwordEncoder;
    private final SystemSettingsService systemSettingsService;

    public AccountService(AppUserRepository userRepository,
                          AppRoleRepository roleRepository,
                          LanguagePreferenceRepository languagePreferenceRepository,
                          PasswordEncoder passwordEncoder,
                          SystemSettingsService systemSettingsService) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.languagePreferenceRepository = languagePreferenceRepository;
        this.passwordEncoder = passwordEncoder;
        this.systemSettingsService = systemSettingsService;
    }

    @Transactional
    public AppUser createUser(String name,
                              String phone,
                              String email,
                              String password,
                              AccountType accountType,
                              String roleName,
                              LanguageCode languageCode,
                              Institution institution,
                              boolean verified) {
        if (accountType == AccountType.INSTITUTIONAL_PROVIDER) {
            throw new IllegalArgumentException(
                    "Institutional providers are institution-managed records, not login accounts");
        }
        PasswordPolicy.validate(password);
        if (userRepository.existsByPhone(phone)) {
            throw new IllegalArgumentException("Phone number is already registered");
        }
        if (email != null && !email.isBlank() && userRepository.existsByEmail(email)) {
            throw new IllegalArgumentException("Email address is already registered");
        }

        if (accountType == null || roleName == null || !accountType.name().equals(roleName.trim())) {
            throw new IllegalArgumentException("Platform role must match the account type");
        }
        AppRole role = roleRepository.findByName(accountType.name())
                .orElseThrow(() -> new IllegalStateException(
                        "Role is missing from the database: " + accountType.name()));

        AppUser user = new AppUser();
        user.setName(name);
        user.setPhone(phone);
        user.setEmail(email == null || email.isBlank() ? null : email);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setVerified(verified);
        user.setActive(true);
        user.setConsentGiven(false);
        user.setAccountType(accountType);
        user.setRole(role);
        user.setInstitution(institution);

        AppUser saved = userRepository.save(user);

        LanguagePreference preference = new LanguagePreference();
        preference.setUser(saved);
        preference.setLanguageCode(languageCode == null ? systemSettingsService.getDefaultLanguage() : languageCode);
        languagePreferenceRepository.save(preference);

        return saved;
    }

    @Transactional
    public void completeRequiredPasswordChange(String username, String newPassword) {
        AppUser user = userRepository.findByPhone(username)
                .or(() -> userRepository.findByEmail(username))
                .orElseThrow(() -> new IllegalArgumentException("Account not found"));
        if (!user.isMustChangePassword()) {
            throw new IllegalStateException("A required password change is not pending");
        }
        PasswordPolicy.validate(newPassword);
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setMustChangePassword(false);
        userRepository.save(user);
    }
}
