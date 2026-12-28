package com.example.conversationHub;

import com.example.conversationHub.domain.AppUser;
import com.example.conversationHub.domain.Booking;
import com.example.conversationHub.domain.Institution;
import com.example.conversationHub.domain.Notification;
import com.example.conversationHub.domain.Provider;
import com.example.conversationHub.domain.enums.AccountType;
import com.example.conversationHub.domain.enums.InstitutionPermission;
import com.example.conversationHub.domain.enums.LanguageCode;
import com.example.conversationHub.repository.AppUserRepository;
import com.example.conversationHub.repository.LanguagePreferenceRepository;
import com.example.conversationHub.repository.NotificationRepository;
import com.example.conversationHub.service.InstitutionAccessService;
import com.example.conversationHub.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NotificationFunctionalityTest {

    private static final List<String> BOOKING_KEYS = List.of(
            "booking.requested", "booking.new_request", "booking.approved", "booking.rejected",
            "booking.withdrawn", "booking.cancelled_by_provider", "booking.expired",
            "booking.completed", "booking.no_show", "booking.reschedule_requested",
            "booking.rescheduled", "booking.reschedule_rejected");

    @Test
    void everyBookingNotificationKeyHasEnglishAndSwahiliText() {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasename("messages");
        messages.setDefaultEncoding("UTF-8");

        for (String key : BOOKING_KEYS) {
            for (Locale locale : List.of(Locale.ENGLISH, Locale.forLanguageTag("sw"))) {
                String value = messages.getMessage(key, null, null, locale);
                assertThat(value).as("%s in %s", key, locale).isNotNull().isNotEqualTo(key);
            }
        }
    }

    @Test
    void institutionNotificationScopeIsRecheckedForListAndMarkAll() {
        NotificationRepository notifications = mock(NotificationRepository.class);
        LanguagePreferenceRepository preferences = mock(LanguagePreferenceRepository.class);
        AppUserRepository users = mock(AppUserRepository.class);
        InstitutionAccessService access = mock(InstitutionAccessService.class);
        NotificationService service = new NotificationService(notifications, preferences, users,
                mock(org.springframework.context.MessageSource.class), access);
        AppUser staff = user(12L, AccountType.APPOINTMENT_OFFICER);
        Provider authorizedProvider = provider(21L, 31L, null);
        Provider revokedProvider = provider(22L, 32L, null);
        Notification authorized = notification(staff, booking(user(42L, AccountType.SEEKER), authorizedProvider));
        Notification revoked = notification(staff, booking(user(43L, AccountType.SEEKER), revokedProvider));
        when(users.findByPhone("staff")).thenReturn(Optional.of(staff));
        when(notifications.findByUserIdOrderByCreatedAtDesc(staff.getId()))
                .thenReturn(List.of(authorized, revoked));
        when(notifications.findByUserIdAndReadFalseOrderByCreatedAtDesc(staff.getId()))
                .thenReturn(List.of(authorized, revoked));
        when(access.hasProviderPermission(31L, authorizedProvider, staff, InstitutionPermission.BOOKING_VIEW))
                .thenReturn(true);

        assertThat(service.listMine("staff")).extracting(view -> view.bookingId()).containsExactly(21L);
        assertThat(service.markAllRead("staff")).isEqualTo(1);
        assertThat(authorized.isRead()).isTrue();
        assertThat(revoked.isRead()).isFalse();
        verify(notifications).saveAll(List.of(authorized));
    }

    @Test
    void individualReadRequiresTheAuthenticatedNotificationOwner() {
        NotificationRepository notifications = mock(NotificationRepository.class);
        AppUserRepository users = mock(AppUserRepository.class);
        AppUser seeker = user(44L, AccountType.SEEKER);
        AppUser otherSeeker = user(47L, AccountType.SEEKER);
        Notification notice = notification(seeker,
                booking(seeker, provider(45L, null, user(46L, AccountType.INDEPENDENT_PROVIDER))));
        when(users.findByPhone("seeker")).thenReturn(Optional.of(seeker));
        when(users.findByPhone("other")).thenReturn(Optional.of(otherSeeker));
        when(notifications.findByIdAndUserId(notice.getId(), seeker.getId())).thenReturn(Optional.of(notice));
        when(notifications.findByIdAndUserId(notice.getId(), otherSeeker.getId())).thenReturn(Optional.empty());
        NotificationService service = new NotificationService(notifications,
                mock(LanguagePreferenceRepository.class), users,
                mock(org.springframework.context.MessageSource.class), mock(InstitutionAccessService.class));

        service.markRead(notice.getId(), "seeker");
        assertThat(notice.isRead()).isTrue();
        assertThatThrownBy(() -> service.markRead(notice.getId(), "other"))
                .isInstanceOf(IllegalArgumentException.class);
        verify(notifications).save(notice);
    }

    @Test
    void independentProviderSeesOnlyOwnBookingNotifications() {
        NotificationRepository notifications = mock(NotificationRepository.class);
        AppUserRepository users = mock(AppUserRepository.class);
        InstitutionAccessService access = mock(InstitutionAccessService.class);
        NotificationService service = new NotificationService(notifications,
                mock(LanguagePreferenceRepository.class), users,
                mock(org.springframework.context.MessageSource.class), access);
        AppUser providerUser = user(51L, AccountType.INDEPENDENT_PROVIDER);
        Notification own = notification(providerUser, booking(user(61L, AccountType.SEEKER),
                provider(71L, null, providerUser)));
        Notification other = notification(providerUser, booking(user(62L, AccountType.SEEKER),
                provider(72L, null, user(52L, AccountType.INDEPENDENT_PROVIDER))));
        when(users.findByPhone("provider")).thenReturn(Optional.of(providerUser));
        when(notifications.findByUserIdOrderByCreatedAtDesc(providerUser.getId())).thenReturn(List.of(own, other));

        assertThat(service.listMine("provider")).extracting(view -> view.bookingId()).containsExactly(71L);
        verify(access, never()).hasProviderPermission(org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void mainAdminCannotListOrMarkPrivateAppointmentNotifications() {
        NotificationRepository notifications = mock(NotificationRepository.class);
        AppUserRepository users = mock(AppUserRepository.class);
        AppUser admin = user(81L, AccountType.MAIN_ADMIN);
        Notification privateBooking = notification(admin,
                booking(user(82L, AccountType.SEEKER), provider(83L, null,
                        user(84L, AccountType.INDEPENDENT_PROVIDER))));
        when(users.findByPhone("admin")).thenReturn(Optional.of(admin));
        when(notifications.findByUserIdOrderByCreatedAtDesc(admin.getId())).thenReturn(List.of(privateBooking));
        when(notifications.findByUserIdAndReadFalseOrderByCreatedAtDesc(admin.getId()))
                .thenReturn(List.of(privateBooking));
        NotificationService service = new NotificationService(notifications,
                mock(LanguagePreferenceRepository.class), users,
                mock(org.springframework.context.MessageSource.class), mock(InstitutionAccessService.class));

        assertThat(service.listMine("admin")).isEmpty();
        assertThat(service.unreadCount("admin")).isZero();
        assertThat(service.markAllRead("admin")).isZero();
        assertThat(privateBooking.isRead()).isFalse();
        when(notifications.findByIdAndUserId(privateBooking.getId(), admin.getId()))
                .thenReturn(Optional.of(privateBooking));
        assertThatThrownBy(() -> service.markRead(privateBooking.getId(), "admin"))
                .isInstanceOf(IllegalArgumentException.class);
        verify(notifications).saveAll(List.of());
        verify(notifications, never()).save(privateBooking);
    }

    private static Notification notification(AppUser recipient, Booking booking) {
        Notification notification = new Notification();
        notification.setId(booking.getId());
        notification.setUser(recipient);
        notification.setBooking(booking);
        notification.setMessageKey("booking.approved");
        notification.setLanguageCode(LanguageCode.EN);
        return notification;
    }

    private static Booking booking(AppUser seeker, Provider provider) {
        Booking booking = new Booking();
        booking.setId(provider.getId());
        booking.setSeeker(seeker);
        booking.setProvider(provider);
        return booking;
    }

    private static Provider provider(Long id, Long institutionId, AppUser owner) {
        Provider provider = new Provider();
        provider.setId(id);
        provider.setUser(owner);
        if (institutionId != null) {
            Institution institution = new Institution();
            institution.setId(institutionId);
            provider.setInstitution(institution);
        }
        return provider;
    }

    private static AppUser user(Long id, AccountType type) {
        AppUser user = new AppUser();
        user.setId(id);
        user.setAccountType(type);
        user.setActive(true);
        user.setVerified(true);
        return user;
    }
}
