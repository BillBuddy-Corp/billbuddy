package com.billbuddy.backend.features.auth.model;

import com.billbuddy.backend.features.storage.model.StoredFile;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.util.Objects;

@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "users")
public class User {

    @Id
    @Setter(AccessLevel.NONE)
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    @Column(nullable = false, unique = true)
    private String email;

    // Keycloak's "sub" claim. Null for accounts created before Keycloak until their first login.
    @Column(name = "keycloak_subject", unique = true)
    private String keycloakSubject;

    @Column(name = "mobile_number", unique = true)
    private String mobileNumber;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "profile_pic_file_id")
    private StoredFile profilePicFile;

    @Column(name = "fcm_token")
    private String fcmToken;

    @Column(name = "default_currency")
    private String defaultCurrency;

    @Column(name = "email_verified_at")
    private LocalDateTime emailVerifiedAt;

    @Column(name = "mobile_verified_at")
    private LocalDateTime mobileVerifiedAt;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /** A new account. Keycloak only lets verified emails reach the API, so the email is verified. */
    public static User register(String keycloakSubject, String email, String fullName, String mobileNumber) {
        User user = new User();
        user.keycloakSubject = keycloakSubject;
        user.email = email;
        user.fullName = fullName;
        user.mobileNumber = mobileNumber;
        user.defaultCurrency = "INR";
        user.emailVerifiedAt = LocalDateTime.now();
        return user;
    }

    /** Connects an account that predates Keycloak to its Keycloak identity. */
    public void linkIdentity(String subject) {
        this.keycloakSubject = subject;
        if (this.emailVerifiedAt == null) {
            this.emailVerifiedAt = LocalDateTime.now();
        }
    }

    public void updateProfile(String fullName, StoredFile profilePicFile, String defaultCurrency, String mobileNumber, String fcmToken) {
        this.fullName = fullName;
        this.profilePicFile = profilePicFile;
        this.defaultCurrency = defaultCurrency;
        if (!Objects.equals(this.mobileNumber, mobileNumber)) {
            this.mobileNumber = mobileNumber;
            this.mobileVerifiedAt = null;
        }
        // preserved when omitted -- unlike the other fields here, this isn't something a human
        // edits in a profile form, it's refreshed independently by the client's own push SDK, so
        // a routine name/currency update must not silently wipe an already-registered device
        if (fcmToken != null) {
            this.fcmToken = fcmToken;
        }
    }

}
