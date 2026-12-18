package uz.testgenerator.security;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.OidcUserInfo;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import uz.testgenerator.domain.UserEntity;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Tizimga kirgan foydalanuvchi. Email/parol bilan ham, Google orqali ham kirganda
 * shu klass ishlatiladi, shuning uchun controllerlarda
 * {@code @AuthenticationPrincipal AppUserPrincipal me} yetarli.
 */
public class AppUserPrincipal implements UserDetails, OidcUser {

    private final Long id;
    private final String username;
    private final String email;
    private final String fullName;
    private final String passwordHash;
    private final boolean admin;
    private final boolean enabled;

    private final OidcIdToken idToken;
    private final OidcUserInfo userInfo;
    private final Map<String, Object> attributes;

    private AppUserPrincipal(UserEntity user, OidcIdToken idToken, OidcUserInfo userInfo, Map<String, Object> attributes) {
        this.id = user.getId();
        this.username = user.getUsername();
        this.email = user.getEmail();
        this.fullName = user.getFullName();
        this.passwordHash = user.getPasswordHash();
        this.admin = user.isAdmin();
        this.enabled = user.isEnabled();
        this.idToken = idToken;
        this.userInfo = userInfo;
        this.attributes = attributes;
    }

    public static AppUserPrincipal of(UserEntity user) {
        return new AppUserPrincipal(user, null, null, Map.of());
    }

    public static AppUserPrincipal of(UserEntity user, OidcUser oidcUser) {
        return new AppUserPrincipal(user, oidcUser.getIdToken(), oidcUser.getUserInfo(), oidcUser.getAttributes());
    }

    public Long getId() { return id; }
    public String getEmail() { return email; }
    public String getFullName() { return fullName; }
    public boolean isAdmin() { return admin; }

    /** Ismning birinchi so'zi: "Salom, Ali". */
    public String getFirstName() {
        String trimmed = fullName == null ? "" : fullName.trim();
        int space = trimmed.indexOf(' ');
        return space > 0 ? trimmed.substring(0, space) : trimmed;
    }

    /** Avatar uchun bosh harflar: "Ali Valiyev" -> "AV". */
    public String getInitials() {
        StringBuilder sb = new StringBuilder();
        for (String part : (fullName == null ? "" : fullName.trim()).split("\\s+")) {
            if (!part.isEmpty() && sb.length() < 2) sb.append(Character.toUpperCase(part.charAt(0)));
        }
        return sb.isEmpty() ? "?" : sb.toString();
    }

    // --- UserDetails ---

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return admin
            ? List.of(new SimpleGrantedAuthority("ROLE_USER"), new SimpleGrantedAuthority("ROLE_ADMIN"))
            : List.of(new SimpleGrantedAuthority("ROLE_USER"));
    }

    @Override public String getPassword() { return passwordHash; }
    @Override public String getUsername() { return username; }
    @Override public boolean isAccountNonExpired() { return true; }
    @Override public boolean isAccountNonLocked() { return true; }
    @Override public boolean isCredentialsNonExpired() { return true; }
    @Override public boolean isEnabled() { return enabled; }

    // --- OidcUser ---

    @Override public Map<String, Object> getClaims() { return idToken != null ? idToken.getClaims() : Map.of(); }
    @Override public OidcUserInfo getUserInfo() { return userInfo; }
    @Override public OidcIdToken getIdToken() { return idToken; }
    @Override public Map<String, Object> getAttributes() { return attributes; }
    @Override public String getName() { return username; }
}
