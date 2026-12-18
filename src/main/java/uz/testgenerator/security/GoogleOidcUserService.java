package uz.testgenerator.security;

import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;
import uz.testgenerator.domain.UserEntity;
import uz.testgenerator.service.UserService;

/**
 * Google orqali kirish: birinchi kirishda akkaunt avtomatik yaratiladi,
 * shu email bilan oldin ro'yxatdan o'tgan bo'lsa, o'sha akkauntga ulanadi.
 */
@Service
public class GoogleOidcUserService extends OidcUserService {

    public static final String ACCOUNT_DISABLED = "account_disabled";

    private final UserService userService;

    public GoogleOidcUserService(UserService userService) {
        this.userService = userService;
    }

    @Override
    public OidcUser loadUser(OidcUserRequest request) throws OAuth2AuthenticationException {
        OidcUser google = super.loadUser(request);

        if (google.getEmail() == null || !Boolean.TRUE.equals(google.getEmailVerified())) {
            throw new OAuth2AuthenticationException(new OAuth2Error("email_not_verified",
                "Google akkauntingiz emaili tasdiqlanmagan.", null));
        }

        UserEntity user = userService.findOrCreateGoogleUser(google.getSubject(), google.getEmail(), google.getFullName());
        if (!user.isEnabled()) {
            throw new OAuth2AuthenticationException(new OAuth2Error(ACCOUNT_DISABLED, "Akkaunt bloklangan.", null));
        }
        return AppUserPrincipal.of(user, google);
    }
}
