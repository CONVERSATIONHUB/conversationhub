package com.example.conversationHub;

import com.example.conversationHub.domain.InstitutionMembership;
import com.example.conversationHub.domain.InstitutionRole;
import com.example.conversationHub.domain.ServiceEntity;
import com.example.conversationHub.domain.enums.BookingStatus;
import com.example.conversationHub.domain.enums.InstitutionPermission;
import com.example.conversationHub.domain.enums.InstitutionType;
import com.example.conversationHub.domain.enums.LanguageCode;
import com.example.conversationHub.domain.enums.ServiceCategory;
import com.example.conversationHub.domain.enums.ServiceMode;
import com.example.conversationHub.repository.BookingRepository;
import com.example.conversationHub.repository.InstitutionMembershipRepository;
import com.example.conversationHub.repository.InstitutionRoleRepository;
import com.example.conversationHub.repository.ServiceRepository;
import com.example.conversationHub.service.AvailabilityService;
import com.example.conversationHub.service.BookingService;
import com.example.conversationHub.service.IdentityService;
import com.example.conversationHub.service.InstitutionRoleService;
import com.example.conversationHub.service.InstitutionService;
import com.example.conversationHub.service.ProviderManagementService;
import com.example.conversationHub.service.SeekerRegistrationService;
import com.example.conversationHub.service.StaffService;
import com.example.conversationHub.web.dto.AuthRegistrationResponse;
import com.example.conversationHub.web.dto.BookingView;
import com.example.conversationHub.web.dto.CreateBookingRequest;
import com.example.conversationHub.web.dto.CreateInstitutionalProviderRequest;
import com.example.conversationHub.web.dto.CreateStaffRequest;
import com.example.conversationHub.web.dto.InstitutionRequest;
import com.example.conversationHub.web.dto.InstitutionRoleRequest;
import com.example.conversationHub.web.dto.InstitutionRoleView;
import com.example.conversationHub.web.dto.RegisterInstitutionRequest;
import com.example.conversationHub.web.dto.RegisterSeekerRequest;
import com.example.conversationHub.web.dto.SlotRequest;
import com.example.conversationHub.web.dto.StaffView;
import com.example.conversationHub.web.exception.ForbiddenException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Coverage for institution-scoped RBAC: custom roles, delegated management, membership
 * isolation and provider scope. Every test is rolled back.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class InstitutionRbacWorkflowTest {

    private static final String ADMIN = "+255700000000";
    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    @Autowired private InstitutionService institutionService;
    @Autowired private InstitutionRoleService roleService;
    @Autowired private StaffService staffService;
    @Autowired private ProviderManagementService providerManagementService;
    @Autowired private AvailabilityService availabilityService;
    @Autowired private BookingService bookingService;
    @Autowired private SeekerRegistrationService seekerRegistrationService;
    @Autowired private IdentityService identityService;
    @Autowired private InstitutionMembershipRepository membershipRepository;
    @Autowired private InstitutionRoleRepository roleRepository;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private ServiceRepository serviceRepository;

    @Test
    void managerDefinesRolesAssignsStaffAndProtectsTheManagerRole() {
        String managerPhone = phone();
        Long institutionId = registerAndApprove(managerPhone);

        List<InstitutionRoleView> defaults = roleService.listRoles(institutionId, managerPhone);
        assertThat(defaults).extracting(InstitutionRoleView::systemKey)
                .contains(InstitutionRole.SYSTEM_MANAGER, InstitutionRole.SYSTEM_OFFICER,
                        InstitutionRole.SYSTEM_PROVIDER);
        InstitutionRoleView managerRole = defaults.stream()
                .filter(role -> InstitutionRole.SYSTEM_MANAGER.equals(role.systemKey()))
                .findFirst().orElseThrow();
        assertThat(managerRole.permissions()).containsExactlyInAnyOrder(
                InstitutionPermission.values());

        Long frontDeskRoleId = roleService.createRole(institutionId, managerPhone,
                new InstitutionRoleRequest("Front Desk", "Greets and routes requests",
                        Set.of(InstitutionPermission.BOOKING_VIEW,
                                InstitutionPermission.SCHEDULE_MANAGE_ASSIGNED)));

        String staffPhone = phone();
        Long staffId = staffService.createStaff(institutionId, managerPhone,
                new CreateStaffRequest("Front Desk Person", staffPhone, null, "Pass12345!",
                        LanguageCode.EN, frontDeskRoleId));
        staffService.verify(institutionId, staffId, managerPhone);

        StaffView staff = staffService.listStaff(institutionId, managerPhone).stream()
                .filter(view -> view.id().equals(staffId))
                .findFirst().orElseThrow();
        assertThat(staff.roleId()).isEqualTo(frontDeskRoleId);
        assertThat(staff.roleName()).isEqualTo("Front Desk");

        // A role in use cannot be deleted; reassignment is required first.
        assertThatThrownBy(() -> roleService.deleteRole(institutionId, frontDeskRoleId, managerPhone))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Reassign");

        // The protected manager role can never be removed or stripped of permissions.
        assertThatThrownBy(() -> roleService.deleteRole(institutionId, managerRole.id(), managerPhone))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> roleService.updateRolePermissions(
                institutionId, managerRole.id(), managerPhone, Set.of(InstitutionPermission.BOOKING_VIEW)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void delegatedRoleManagerCannotEscalatePermissions() {
        String managerPhone = phone();
        Long institutionId = registerAndApprove(managerPhone);
        Long managerRoleId = roleRepository
                .findByInstitution_IdAndSystemKey(institutionId, InstitutionRole.SYSTEM_MANAGER)
                .orElseThrow().getId();

        Long delegatedRoleId = roleService.createRole(institutionId, managerPhone,
                new InstitutionRoleRequest("Role Administrator", "Can manage some roles",
                        Set.of(InstitutionPermission.ROLE_MANAGE,
                                InstitutionPermission.STAFF_MANAGE,
                                InstitutionPermission.BOOKING_VIEW)));

        String delegatedPhone = phone();
        Long delegatedId = staffService.createStaff(institutionId, managerPhone,
                new CreateStaffRequest("Delegated Admin", delegatedPhone, null, "Pass12345!",
                        LanguageCode.EN, delegatedRoleId));
        staffService.verify(institutionId, delegatedId, managerPhone);

        // Inside their own permission set is allowed.
        Long safeRoleId = roleService.createRole(institutionId, delegatedPhone,
                new InstitutionRoleRequest("Viewer", null,
                        Set.of(InstitutionPermission.BOOKING_VIEW)));
        assertThat(safeRoleId).isNotNull();

        // A delegated manager may not grant a permission they do not hold.
        assertThatThrownBy(() -> roleService.createRole(institutionId, delegatedPhone,
                new InstitutionRoleRequest("Auditor", null,
                        Set.of(InstitutionPermission.REPORT_VIEW))))
                .isInstanceOf(ForbiddenException.class);

        // Nor may they hand out the protected manager role.
        String otherPhone = phone();
        Long otherId = staffService.createStaff(institutionId, managerPhone,
                new CreateStaffRequest("Other Staff", otherPhone, null, "Pass12345!",
                        LanguageCode.EN, null));
        staffService.verify(institutionId, otherId, managerPhone);
        assertThatThrownBy(() -> staffService.changeRole(
                institutionId, otherId, managerRoleId, delegatedPhone))
                .isInstanceOf(ForbiddenException.class);

        // Nor edit the manager role.
        assertThatThrownBy(() -> roleService.updateRolePermissions(
                institutionId, managerRoleId, delegatedPhone, Set.of(InstitutionPermission.BOOKING_VIEW)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rolesAndMembershipsNeverCrossInstitutionBoundaries() {
        String managerA = phone();
        String managerB = phone();
        Long institutionA = registerAndApprove(managerA);
        Long institutionB = registerAndApprove(managerB);

        assertThatThrownBy(() -> roleService.listRoles(institutionB, managerA))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> roleService.createRole(institutionB, managerA,
                new InstitutionRoleRequest("Intruder", null, Set.of(InstitutionPermission.BOOKING_VIEW))))
                .isInstanceOf(ForbiddenException.class);

        // The same global account can hold a different role in each institution.
        String sharedPhone = phone();
        Long staffA = staffService.createStaff(institutionA, managerA,
                new CreateStaffRequest("Shared Person", sharedPhone, null, "Pass12345!",
                        LanguageCode.EN, null));
        Long staffB = staffService.createStaff(institutionB, managerB,
                new CreateStaffRequest("Shared Person", sharedPhone, null, "Pass12345!",
                        LanguageCode.EN, null));
        staffService.verify(institutionA, staffA, managerA);
        staffService.verify(institutionB, staffB, managerB);
        assertThat(staffA).isEqualTo(staffB);

        Long roleB = roleService.createRole(institutionB, managerB,
                new InstitutionRoleRequest("B Only", null,
                        Set.of(InstitutionPermission.BOOKING_VIEW)));
        staffService.changeRole(institutionB, staffB, roleB, managerB);

        InstitutionMembership membershipA = membershipRepository
                .findByInstitution_IdAndUser_Id(institutionA, staffA).orElseThrow();
        InstitutionMembership membershipB = membershipRepository
                .findByInstitution_IdAndUser_Id(institutionB, staffB).orElseThrow();
        assertThat(membershipA.getRole().getSystemKey()).isEqualTo(InstitutionRole.SYSTEM_OFFICER);
        assertThat(membershipB.getRole().getId()).isEqualTo(roleB);

        // Staff in A cannot be managed through B, or vice versa.
        assertThatThrownBy(() -> staffService.removeStaff(institutionB, staffA, managerA))
                .isInstanceOf(ForbiddenException.class);

        // A provider from one institution cannot be put in another institution's scope.
        Long providerA = createAndVerifyProvider(institutionA, managerA);
        Long officerB = staffService.createStaff(institutionB, managerB,
                new CreateStaffRequest("Officer B", phone(), null, "Pass12345!",
                        LanguageCode.EN, null));
        assertThatThrownBy(() -> staffService.setAssignedProviders(
                institutionB, officerB, List.of(providerA), managerB))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not belong");
    }

    @Test
    void receptionistOnlySeesAndDecidesAssignedProviders() {
        String managerPhone = phone();
        Long institutionId = registerAndApprove(managerPhone);
        Long providerOne = createAndVerifyProvider(institutionId, managerPhone);
        Long providerTwo = createAndVerifyProvider(institutionId, managerPhone);

        String officerPhone = phone();
        Long officerId = staffService.createStaff(institutionId, managerPhone,
                new CreateStaffRequest("Receptionist", officerPhone, null, "Pass12345!",
                        LanguageCode.EN, null));
        staffService.verify(institutionId, officerId, managerPhone);
        staffService.setAssignedProviders(institutionId, officerId, List.of(providerOne), managerPhone);

        Long slotOne = availabilityService.createSlot(providerOne, managerPhone,
                slot(LocalDateTime.now().plusDays(1)));
        Long slotTwo = availabilityService.createSlot(providerTwo, managerPhone,
                slot(LocalDateTime.now().plusDays(2)));
        String seekerPhone = registerVerifiedSeeker();
        Long bookingOne = bookingService.requestBooking(seekerPhone,
                new CreateBookingRequest(providerOne, slotOne, null, false, null, null));
        Long bookingTwo = bookingService.requestBooking(seekerPhone,
                new CreateBookingRequest(providerTwo, slotTwo, null, false, null, null));

        List<BookingView> visible = bookingService.institutionBookings(officerPhone);
        assertThat(visible).extracting(BookingView::id)
                .containsExactly(bookingOne);
        assertThat(bookingService.getBooking(bookingOne, officerPhone).status())
                .isEqualTo(BookingStatus.PENDING);
        assertThatThrownBy(() -> bookingService.getBooking(bookingTwo, officerPhone))
                .isInstanceOf(ForbiddenException.class);

        assertThatThrownBy(() -> bookingService.approve(bookingTwo, officerPhone, null))
                .isInstanceOf(ForbiddenException.class);
        bookingService.approve(bookingOne, officerPhone, null);
        assertThat(bookingRepository.findById(bookingOne).orElseThrow().getStatus())
                .isEqualTo(BookingStatus.CONFIRMED);

        // Schedule management is scoped the same way.
        assertThatThrownBy(() -> availabilityService.createSlot(providerTwo, officerPhone,
                slot(LocalDateTime.now().plusDays(3))))
                .isInstanceOf(ForbiddenException.class);
        assertThat(availabilityService.createSlot(providerOne, officerPhone,
                slot(LocalDateTime.now().plusDays(4)))).isNotNull();
    }

    private Long registerAndApprove(String managerPhone) {
        Long id = institutionService.registerInstitution(
                new RegisterInstitutionRequest(institutionRequest(), "Manager", managerPhone,
                        email(), "Pass12345!", LanguageCode.EN), ADMIN);
        institutionService.approve(id, ADMIN);
        return id;
    }

    private InstitutionRequest institutionRequest() {
        return new InstitutionRequest("RBAC Institution", InstitutionType.GOVERNMENT,
                "Dar es Salaam", phone(), email(), "Sample address");
    }

    private Long createAndVerifyProvider(Long institutionId, String managerPhone) {
        ServiceEntity service = serviceRepository
                .findByCategoryAndServiceType(ServiceCategory.INSTITUTIONAL, "Institutional appointment")
                .orElseThrow();
        Long providerId = providerManagementService.createInstitutionalProvider(institutionId,
                managerPhone, new CreateInstitutionalProviderRequest("Leader", phone(), email(),
                        "Pass12345!", LanguageCode.EN, service.getId(), "Leadership",
                        ServiceMode.IN_PERSON, 48, "Cancel before the day.", "Dar es Salaam",
                        "National ID", "-degree", "ref-1", 0, 24,
                        "No-show rule", 24));
        providerManagementService.verifyInstitutionalProvider(institutionId, providerId, managerPhone);
        return providerId;
    }

    private String registerVerifiedSeeker() {
        String phone = phone();
        AuthRegistrationResponse registration = seekerRegistrationService.registerWithVerification(
                new RegisterSeekerRequest("Seeker", phone, email(), "Pass12345!",
                        LanguageCode.EN, true));
        identityService.verifyChallenge(registration.challengeId(), registration.code());
        return phone;
    }

    private SlotRequest slot(LocalDateTime start) {
        return new SlotRequest(start, start.plusMinutes(30), 1, false);
    }

    private static String phone() {
        return "+2557" + String.format("%07d", 2000000 + SEQUENCE.incrementAndGet());
    }

    private static String email() {
        return "rbac" + SEQUENCE.incrementAndGet() + "@example.test";
    }
}
