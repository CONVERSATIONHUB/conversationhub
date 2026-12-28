package com.example.conversationHub.service;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.Institution;
import com.example.conversationHub.domain.InstitutionMembership;
import com.example.conversationHub.domain.InstitutionRole;
import com.example.conversationHub.domain.InstitutionStaffProvider;
import com.example.conversationHub.domain.Provider;
import com.example.conversationHub.domain.VerificationRecord;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.InstitutionPermission;
import com.example.conversationHub.domain.enums.VerificationDecision;
import com.example.conversationHub.repository.AppUserRepository;
import com.example.conversationHub.repository.InstitutionMembershipRepository;
import com.example.conversationHub.repository.InstitutionStaffProviderRepository;
import com.example.conversationHub.repository.ProviderRepository;
import com.example.conversationHub.repository.VerificationRecordRepository;
import com.example.conversationHub.web.dto.CreateStaffRequest;
import com.example.conversationHub.web.dto.StaffView;
import com.example.conversationHub.web.dto.StaffRegistrationResult;
import com.example.conversationHub.web.exception.ForbiddenException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Institution-scoped staff and membership management. Replaces the old account-type-only model:
 * a staff member is a global account plus one institution membership carrying a custom role
 * (FR-2.5, FR-3.5, FR-3.6).
 */
@Service
@Transactional
public class StaffService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final AppUserRepository userRepository;
    private final InstitutionMembershipRepository membershipRepository;
    private final InstitutionStaffProviderRepository staffProviderRepository;
    private final ProviderRepository providerRepository;
    private final VerificationRecordRepository verificationRecordRepository;
    private final AccountService accountService;
    private final InstitutionAccessService accessService;
    private final InstitutionRoleService roleService;
    private final AuditService auditService;

    public StaffService(AppUserRepository userRepository,
                        InstitutionMembershipRepository membershipRepository,
                        InstitutionStaffProviderRepository staffProviderRepository,
                        ProviderRepository providerRepository,
                        VerificationRecordRepository verificationRecordRepository,
                        AccountService accountService,
                        InstitutionAccessService accessService,
                        InstitutionRoleService roleService,
                        AuditService auditService) {
        this.userRepository = userRepository;
        this.membershipRepository = membershipRepository;
        this.staffProviderRepository = staffProviderRepository;
        this.providerRepository = providerRepository;
        this.verificationRecordRepository = verificationRecordRepository;
        this.accountService = accountService;
        this.accessService = accessService;
        this.roleService = roleService;
        this.auditService = auditService;
    }

    public Long createStaff(Long institutionId, String username, CreateStaffRequest request) {
        return createStaffWithTemporaryCredential(institutionId, username, request).staffUserId();
    }

    /** Creates or reactivates one institution membership and returns a credential only for a new account. */
    public StaffRegistrationResult createStaffWithTemporaryCredential(
            Long institutionId, String username, CreateStaffRequest request) {
        AppUser actor = accessService.requireUser(username);
        accessService.require(institutionId, username, InstitutionPermission.STAFF_MANAGE);
        Institution institution = accessService.requireInstitution(institutionId);
        InstitutionRole role = roleService.resolveAssignableRole(institutionId, request.roleId(), actor);

        AppUser staff = findByPhoneOrEmail(request.phone(), request.email());
        InstitutionMembership existing = staff == null ? null
                : membershipRepository.findByInstitution_IdAndUser_Id(institutionId, staff.getId())
                        .orElse(null);
        if (existing != null && existing.isActive()) {
            throw new IllegalStateException("This account is already a member of the institution");
        }
        if (staff != null) {
            if (!staff.isActive()) {
                throw new IllegalStateException("This account is inactive");
            }
            boolean belongsToAnotherInstitution = membershipRepository.findByUser_Id(staff.getId()).stream()
                    .anyMatch(membership -> !Objects.equals(
                            membership.getInstitution().getId(), institutionId));
            if (belongsToAnotherInstitution
                    || (staff.getInstitution() != null
                    && !Objects.equals(staff.getInstitution().getId(), institutionId))) {
                throw new IllegalStateException("A staff account can belong to only one institution");
            }
        }
        String temporaryPassword = null;
        if (staff == null) {
            temporaryPassword = generateTemporaryPassword();
            staff = accountService.createUser(
                    request.name(),
                    request.phone(),
                    request.email(),
                    temporaryPassword,
                    AccountType.APPOINTMENT_OFFICER,
                    "APPOINTMENT_OFFICER",
                    request.languageCode(),
                    institution,
                    false
            );
            staff.setMustChangePassword(true);
            userRepository.save(staff);
        } else {
            if (staff.getAccountType() == AccountType.MAIN_ADMIN) {
                throw new IllegalArgumentException("A main administrator cannot be institution staff");
            }
            if (staff.getInstitution() == null) {
                staff.setInstitution(institution);
                userRepository.save(staff);
            }
        }

        InstitutionMembership membership = existing == null ? new InstitutionMembership() : existing;
        membership.setInstitution(institution);
        membership.setUser(staff);
        membership.setRole(role);
        membership.setActive(true);
        InstitutionMembership saved = membershipRepository.save(membership);

        if (!staff.isVerified()) {
            recordPendingVerification(institution, staff);
        }
        auditService.recordInstitution(actor, institution,
                existing == null ? "STAFF_CREATED" : "STAFF_REACTIVATED",
                "INSTITUTION_MEMBERSHIP", saved.getId(),
                Map.of("userId", staff.getId(), "roleId", role.getId()));
        auditService.recordInstitution(actor, institution, "ROLE_ASSIGNED",
                "APP_USER", staff.getId(), Map.of("roleId", role.getId()));
        String loginIdentifier = staff.getPhone() == null || staff.getPhone().isBlank()
                ? staff.getEmail() : staff.getPhone();
        return new StaffRegistrationResult(staff.getId(), staff.getName(), loginIdentifier, temporaryPassword);
    }

    @Transactional(readOnly = true)
    public List<StaffView> listStaff(Long institutionId, String username) {
        accessService.require(institutionId, username, InstitutionPermission.STAFF_MANAGE);
        return membershipRepository.findByInstitution_IdOrderByUser_NameAsc(institutionId).stream()
                .map(this::toView)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<StaffView> listManagers(Long institutionId, String username) {
        accessService.require(institutionId, username, InstitutionPermission.STAFF_MANAGE);
        return membershipRepository.findByInstitution_IdOrderByUser_NameAsc(institutionId).stream()
                .filter(InstitutionMembership::isActive)
                .filter(accessService::isUsableMembership)
                .filter(membership -> InstitutionRole.SYSTEM_MANAGER.equals(
                        membership.getRole().getSystemKey()))
                .map(this::toView)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<StaffView> listPendingStaff(Long institutionId, String username) {
        accessService.require(institutionId, username, InstitutionPermission.STAFF_MANAGE);
        return membershipRepository.findByInstitution_IdOrderByUser_NameAsc(institutionId).stream()
                .filter(membership -> membership.isActive() && !membership.getUser().isVerified())
                .map(this::toView)
                .toList();
    }

    /** FR-3.6: membership is deactivated, never hard-deleted. */
    public void removeStaff(Long institutionId, Long staffUserId, String username) {
        AppUser actor = accessService.requireUser(username);
        accessService.require(institutionId, username, InstitutionPermission.STAFF_MANAGE);
        InstitutionMembership membership = requireMembership(institutionId, staffUserId);
        if (isOwnerManager(institutionId, membership.getUser())) {
            throw new IllegalStateException("The institution manager cannot be removed");
        }
        membership.setActive(false);
        membershipRepository.save(membership);
        List<Long> providerIds = staffProviderRepository.findByMembership_Id(membership.getId()).stream()
                .map(link -> link.getProvider().getId())
                .toList();
        staffProviderRepository.deleteByMembership_Id(membership.getId());
        auditService.recordInstitution(actor, membership.getInstitution(), "STAFF_REMOVED",
                "INSTITUTION_MEMBERSHIP", membership.getId(),
                Map.of("userId", staffUserId, "providerIds", providerIds));
    }

    public void verify(Long institutionId, Long staffUserId, String username) {
        decide(institutionId, staffUserId, username, true, "STAFF_VERIFIED");
    }

    public void reject(Long institutionId, Long staffUserId, String username) {
        decide(institutionId, staffUserId, username, false, "STAFF_VERIFICATION_REJECTED");
    }

    public void changeRole(Long institutionId, Long staffUserId, Long roleId, String username) {
        AppUser actor = accessService.requireUser(username);
        accessService.require(institutionId, username, InstitutionPermission.STAFF_MANAGE);
        InstitutionMembership membership = requireMembership(institutionId, staffUserId);
        if (isOwnerManager(institutionId, membership.getUser())) {
            throw new IllegalStateException("The institution manager role cannot be changed");
        }
        InstitutionRole role = roleService.resolveAssignableRole(institutionId, roleId, actor);
        membership.setRole(role);
        membershipRepository.save(membership);
        auditService.recordInstitution(actor, membership.getInstitution(), "ROLE_ASSIGNED",
                "APP_USER", membership.getUser().getId(),
                Map.of("roleId", role.getId(), "membershipId", membership.getId()));
    }

    public void setAssignedProviders(Long institutionId, Long staffUserId,
                                     List<Long> providerIds, String username) {
        AppUser actor = accessService.requireUser(username);
        accessService.require(institutionId, username, InstitutionPermission.STAFF_MANAGE);
        InstitutionMembership membership = requireMembership(institutionId, staffUserId);
        InstitutionMembership actorMembership = accessService.findMembership(institutionId, actor.getId());

        Set<Long> requested = providerIds == null ? Set.of() : new LinkedHashSet<>(providerIds);
        Set<Provider> providers = new LinkedHashSet<>();
        for (Long providerId : requested) {
            Provider provider = providerRepository.findById(providerId)
                    .orElseThrow(() -> new IllegalArgumentException("Provider not found: " + providerId));
            if (provider.getInstitution() == null
                    || !Objects.equals(provider.getInstitution().getId(), institutionId)) {
                throw new IllegalArgumentException("Provider does not belong to this institution");
            }
            if (!accessService.isOwnerManager(institutionId, actor)
                    && !accessService.permissions(actorMembership)
                            .contains(InstitutionPermission.SCHEDULE_MANAGE_ALL)
                    && !accessService.canAccessProvider(actorMembership, actor, provider)) {
                throw new ForbiddenException(
                        "You can only assign providers you are authorised to manage");
            }
            providers.add(provider);
        }

        List<Long> previousProviderIds = staffProviderRepository.findByMembership_Id(membership.getId()).stream()
                .map(link -> link.getProvider().getId())
                .toList();
        staffProviderRepository.deleteByMembership_Id(membership.getId());
        for (Provider provider : providers) {
            InstitutionStaffProvider link = new InstitutionStaffProvider();
            link.setMembership(membership);
            link.setProvider(provider);
            staffProviderRepository.save(link);
        }
        auditService.recordInstitution(actor, membership.getInstitution(), "PROVIDER_SCOPE_UPDATED",
                "INSTITUTION_MEMBERSHIP", membership.getId(),
                Map.of("previousProviderIds", previousProviderIds,
                        "providerIds", providers.stream().map(Provider::getId).toList()));
    }

    private void decide(Long institutionId, Long staffUserId, String username,
                        boolean approved, String action) {
        AppUser actor = accessService.requireUser(username);
        accessService.require(institutionId, username, InstitutionPermission.STAFF_MANAGE);
        InstitutionMembership membership = requireMembership(institutionId, staffUserId);
        AppUser staff = membership.getUser();
        if (Objects.equals(staff.getId(), actor.getId()) || isOwnerManager(institutionId, staff)) {
            throw new IllegalArgumentException("A manager cannot verify their own account");
        }
        if (staff.getAccountType() == AccountType.MAIN_ADMIN) {
            throw new IllegalArgumentException("A main administrator cannot be institution staff");
        }

        membership.setActive(approved);
        membershipRepository.save(membership);

        // An account may belong to several institutions. Rejecting this membership must not
        // disable the same person's verified account elsewhere.
        if (approved) {
            staff.setVerified(true);
        } else {
            boolean hasOtherActiveMembership = membershipRepository
                    .findByUser_IdAndActiveTrue(staff.getId()).stream()
                    .anyMatch(other -> !Objects.equals(other.getId(), membership.getId()));
            if (!hasOtherActiveMembership) {
                staff.setVerified(false);
            }
        }
        userRepository.save(staff);

        VerificationRecord record = new VerificationRecord();
        record.setInstitution(membership.getInstitution());
        record.setCredentialReference(staff.getPhone());
        record.setDecision(approved ? VerificationDecision.APPROVED : VerificationDecision.REJECTED);
        record.setDecidedBy(actor);
        record.setDecidedAt(LocalDateTime.now());
        verificationRecordRepository.save(record);

        auditService.recordInstitution(actor, membership.getInstitution(), action,
                "APP_USER", staff.getId(),
                Map.of("membershipId", membership.getId(), "approved", approved));
        if (approved) {
            auditService.recordInstitution(actor, membership.getInstitution(), "ROLE_ASSIGNED",
                    "APP_USER", staff.getId(),
                    Map.of("membershipId", membership.getId(),
                            "roleId", membership.getRole().getId()));
        }
    }

    private InstitutionMembership requireMembership(Long institutionId, Long staffUserId) {
        return membershipRepository.findByInstitution_IdAndUser_Id(institutionId, staffUserId)
                .orElseThrow(() -> new IllegalArgumentException("Staff account not found"));
    }

    private AppUser findByPhoneOrEmail(String phone, String email) {
        AppUser byPhone = phone == null ? null : userRepository.findByPhone(phone).orElse(null);
        if (byPhone != null) {
            return byPhone;
        }
        return email == null || email.isBlank() ? null : userRepository.findByEmail(email).orElse(null);
    }

    private boolean isOwnerManager(Long institutionId, AppUser user) {
        return accessService.isOwnerManager(institutionId, user);
    }

    private void recordPendingVerification(Institution institution, AppUser staff) {
        VerificationRecord record = new VerificationRecord();
        record.setInstitution(institution);
        record.setCredentialReference(staff.getPhone());
        record.setDecision(VerificationDecision.PENDING);
        verificationRecordRepository.save(record);
    }

    private String generateTemporaryPassword() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private StaffView toView(InstitutionMembership membership) {
        AppUser user = membership.getUser();
        List<Long> providerIds = staffProviderRepository.findByMembership_Id(membership.getId()).stream()
                .map(link -> link.getProvider().getId())
                .toList();
        return new StaffView(
                membership.getId(),
                user.getId(),
                user.getName(),
                user.getPhone(),
                user.getEmail(),
                user.getAccountType(),
                user.isVerified(),
                membership.isActive(),
                membership.getRole().getId(),
                membership.getRole().getName(),
                providerIds
        );
    }
}
