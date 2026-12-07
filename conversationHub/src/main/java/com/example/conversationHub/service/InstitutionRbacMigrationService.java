package com.example.conversationHub.service;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.Institution;
import com.example.conversationHub.domain.InstitutionMembership;
import com.example.conversationHub.domain.InstitutionRole;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.repository.AppUserRepository;
import com.example.conversationHub.repository.InstitutionMembershipRepository;
import com.example.conversationHub.repository.InstitutionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

/**
 * One-time, idempotent migration for databases created before institution roles existed.
 *
 * <p>Every institution gets its bootstrap roles, the designated manager gets the protected
 * manager membership, and existing institution staff/provider accounts get a sensible default
 * membership. Custom roles assigned after this release are never overwritten.</p>
 */
@Service
public class InstitutionRbacMigrationService {

    private static final Logger log = LoggerFactory.getLogger(InstitutionRbacMigrationService.class);

    private final InstitutionRepository institutionRepository;
    private final AppUserRepository userRepository;
    private final InstitutionMembershipRepository membershipRepository;
    private final InstitutionRoleService roleService;

    public InstitutionRbacMigrationService(InstitutionRepository institutionRepository,
                                           AppUserRepository userRepository,
                                           InstitutionMembershipRepository membershipRepository,
                                           InstitutionRoleService roleService) {
        this.institutionRepository = institutionRepository;
        this.userRepository = userRepository;
        this.membershipRepository = membershipRepository;
        this.roleService = roleService;
    }

    @Transactional
    public void migrateExistingInstitutions() {
        for (Institution institution : institutionRepository.findAll()) {
            roleService.ensureDefaultRoles(institution, institution.getManager());

            AppUser manager = institution.getManager();
            if (manager != null) {
                ensureMembership(institution, manager, InstitutionRole.SYSTEM_MANAGER, true);
            }

            for (AppUser user : userRepository.findByInstitution_Id(institution.getId())) {
                if (user.getAccountType() == AccountType.MAIN_ADMIN
                        || user.getAccountType() == AccountType.SEEKER
                        || user.getAccountType() == AccountType.GUEST) {
                    continue;
                }
                if (manager != null && Objects.equals(manager.getId(), user.getId())) {
                    continue;
                }
                ensureMembership(institution, user, defaultSystemKey(user.getAccountType()), false);
            }
        }
    }

    private String defaultSystemKey(AccountType accountType) {
        if (accountType == AccountType.INSTITUTIONAL_PROVIDER) {
            return InstitutionRole.SYSTEM_PROVIDER;
        }
        return InstitutionRole.SYSTEM_OFFICER;
    }

    private void ensureMembership(Institution institution, AppUser user, String systemKey,
                                  boolean forceRole) {
        InstitutionMembership membership = membershipRepository
                .findByInstitution_IdAndUser_Id(institution.getId(), user.getId())
                .orElse(null);
        if (membership != null && !forceRole && membership.getRole() != null) {
            return;
        }

        InstitutionRole role = roleService.defaultRole(institution.getId(), systemKey);
        if (membership == null) {
            membership = new InstitutionMembership();
            membership.setInstitution(institution);
            membership.setUser(user);
            membership.setActive(true);
        }
        membership.setRole(role);
        if (forceRole) {
            membership.setActive(true);
        }
        membershipRepository.save(membership);
        log.info("Ensured {} membership for user {} in institution {}",
                systemKey, user.getId(), institution.getId());
    }
}
