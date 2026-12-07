package com.example.conversationHub.domain;

import com.example.conversationHub.domain.enums.InstitutionPermission;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * A role defined by a single institution. Role names are unique per institution, not globally,
 * so a hospital and a counselling centre can both use a name such as "Doctor" with different
 * permissions (FR-2.5).
 */
@Entity
@Table(name = "institution_role",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_institution_role_name",
                columnNames = {"institution_id", "name"}))
@Getter
@Setter
@NoArgsConstructor
public class InstitutionRole {

    /** System role created automatically for every institution. */
    public static final String SYSTEM_MANAGER = "MANAGER";
    public static final String SYSTEM_OFFICER = "OFFICER";
    public static final String SYSTEM_PROVIDER = "PROVIDER";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "institution_id", nullable = false)
    private Institution institution;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(length = 255)
    private String description;

    /**
     * A stable marker for bootstrap roles. The user-editable name stays in {@link #name}, so
     * renaming "Receptionist" does not break the application.
     */
    @Column(name = "system_key", length = 40)
    private String systemKey;

    /**
     * Protected roles cannot be deleted or renamed. The manager role is protected so an
     * institution can never end up without an administrator.
     */
    @Column(name = "is_protected", nullable = false)
    private boolean protectedRole;

    @Column(nullable = false)
    private boolean active = true;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_user_id")
    private AppUser createdBy;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "institution_role_permission",
            joinColumns = @JoinColumn(name = "role_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "permission_code", nullable = false, length = 60)
    private Set<InstitutionPermission> permissions = new LinkedHashSet<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
        if (permissions == null) {
            permissions = new LinkedHashSet<>();
        }
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
