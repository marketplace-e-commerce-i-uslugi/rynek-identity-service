package pl.rynek.identity.api;

import java.util.UUID;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import pl.rynek.identity.account.AccountService;
import pl.rynek.identity.account.PasswordResetService;
import pl.rynek.identity.account.PhoneVerificationService;
import pl.rynek.identity.api.dto.AuthTokensResponse;
import pl.rynek.identity.api.dto.ConfirmPhoneVerificationRequest;
import pl.rynek.identity.api.dto.LoginRequest;
import pl.rynek.identity.api.dto.LoginWithGoogleRequest;
import pl.rynek.identity.api.dto.RefreshTokenRequest;
import pl.rynek.identity.api.dto.RegisterRequest;
import pl.rynek.identity.api.dto.RequestPasswordResetRequest;
import pl.rynek.identity.api.dto.RequestPhoneVerificationRequest;
import pl.rynek.identity.api.dto.ResetPasswordRequest;
import pl.rynek.identity.auth.AuthService;

@RestController
public class AuthController {

    private final AccountService accounts;
    private final AuthService auth;
    private final PasswordResetService passwordReset;
    private final PhoneVerificationService phoneVerification;

    public AuthController(AccountService accounts, AuthService auth, PasswordResetService passwordReset,
                          PhoneVerificationService phoneVerification) {
        this.accounts = accounts;
        this.auth = auth;
        this.passwordReset = passwordReset;
        this.phoneVerification = phoneVerification;
    }

    /**
     * Rejestracja (e-mail/telefon + hasło). Dostęp: pub.
     */
    @PostMapping("/api/v1/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthTokensResponse register(@Valid @RequestBody RegisterRequest request) {
        return auth.startSession(accounts.register(request));
    }

    /**
     * Logowanie, zwraca access + refresh token. Dostęp: pub.
     */
    @PostMapping("/api/v1/auth/login")
    public AuthTokensResponse login(@Valid @RequestBody LoginRequest request) {
        return auth.login(request.login(), request.password());
    }

    /**
     * Logowanie przez Google. Dostęp: pub.
     */
    @PostMapping("/api/v1/auth/oauth/google")
    public AuthTokensResponse loginWithGoogle(@Valid @RequestBody LoginWithGoogleRequest request) {
        return auth.loginWithGoogle(request.idToken());
    }

    /**
     * Odświeżenie tokenu. Dostęp: pub.
     */
    @PostMapping("/api/v1/auth/refresh")
    public AuthTokensResponse refreshToken(@Valid @RequestBody RefreshTokenRequest request) {
        return auth.refresh(request.refreshToken());
    }

    /**
     * Unieważnienie refresh tokenu. Dostęp: user.
     */
    @PostMapping("/api/v1/auth/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@AuthenticationPrincipal Jwt token) {
        auth.logout(UUID.fromString(token.getClaimAsString("sid")));
    }

    /**
     * Aktywne sesje konta (urządzenia), od najnowszej; {@code current} oznacza tę, z której pytasz. Dostęp: user.
     */
    @GetMapping("/api/v1/users/me/sessions")
    public java.util.List<AuthService.SessionInfo> listSessions(@AuthenticationPrincipal Jwt token) {
        return auth.sessionsOf(UUID.fromString(token.getSubject()), UUID.fromString(token.getClaimAsString("sid")));
    }

    /**
     * Wylogowanie ze wszystkich urządzeń poza bieżącym. Dostęp: user.
     */
    @PostMapping("/api/v1/users/me/sessions/logout-others")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logoutOtherSessions(@AuthenticationPrincipal Jwt token) {
        auth.logoutOthers(UUID.fromString(token.getSubject()), UUID.fromString(token.getClaimAsString("sid")));
    }

    /**
     * Prośba o reset hasła: zawsze 204, także dla nieznanego adresu. Dostęp: pub.
     */
    @PostMapping("/api/v1/auth/password/forgot")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void requestPasswordReset(@Valid @RequestBody RequestPasswordResetRequest request) {
        passwordReset.request(request.email());
    }

    /**
     * Ustawienie nowego hasła. Dostęp: pub.
     */
    @PostMapping("/api/v1/auth/password/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        passwordReset.reset(request.token(), request.password());
    }

    /**
     * Wysłanie kodu SMS. Dostęp: user.
     */
    @PostMapping("/api/v1/auth/phone/verify/request")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void requestPhoneVerification(@AuthenticationPrincipal Jwt token, @Valid @RequestBody RequestPhoneVerificationRequest request) {
        phoneVerification.request(UUID.fromString(token.getSubject()), request.phone());
    }

    /**
     * Potwierdzenie kodu. Dostęp: user.
     */
    @PostMapping("/api/v1/auth/phone/verify/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirmPhoneVerification(@AuthenticationPrincipal Jwt token, @Valid @RequestBody ConfirmPhoneVerificationRequest request) {
        phoneVerification.confirm(UUID.fromString(token.getSubject()), request.code());
    }
}
