package com.hudisson.localdrive.controller;

import com.hudisson.localdrive.dto.AuthDtos.ChangePasswordRequest;
import com.hudisson.localdrive.dto.AuthDtos.EmailRequest;
import com.hudisson.localdrive.dto.AuthDtos.LoginRequest;
import com.hudisson.localdrive.dto.AuthDtos.MessageResponse;
import com.hudisson.localdrive.dto.AuthDtos.RegisterRequest;
import com.hudisson.localdrive.dto.AuthDtos.ResetPasswordRequest;
import com.hudisson.localdrive.dto.AuthDtos.TokenRequest;
import com.hudisson.localdrive.dto.AuthDtos.UserResponse;
import com.hudisson.localdrive.security.AppUserDetails;
import com.hudisson.localdrive.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("headerName", token.getHeaderName(), "token", token.getToken());
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public MessageResponse register(@Valid @RequestBody RegisterRequest request) {
        auth.register(request);
        return new MessageResponse(
                "Se o e-mail puder ser cadastrado, voce recebera um link de confirmacao.");
    }

    @PostMapping("/confirm-email")
    public MessageResponse confirmEmail(@Valid @RequestBody TokenRequest request) {
        auth.confirmEmail(request.token());
        return new MessageResponse("E-mail confirmado. Agora voce ja pode entrar.");
    }

    @PostMapping("/resend-confirmation")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public MessageResponse resendConfirmation(@Valid @RequestBody EmailRequest request) {
        auth.resendConfirmation(request.email());
        return new MessageResponse(
                "Se houver um cadastro pendente para este e-mail, um novo link sera enviado.");
    }

    @PostMapping("/login")
    public UserResponse login(@Valid @RequestBody LoginRequest request,
                              HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        return UserResponse.from(auth.login(request, httpRequest, httpResponse));
    }

    @PostMapping("/logout")
    public MessageResponse logout(HttpServletRequest request) {
        auth.logout(request);
        return new MessageResponse("Sessao encerrada.");
    }

    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public MessageResponse forgotPassword(@Valid @RequestBody EmailRequest request) {
        auth.forgotPassword(request.email());
        return new MessageResponse(
                "Se houver uma conta ativa para este e-mail, um link de recuperacao sera enviado.");
    }

    @PostMapping("/reset-password")
    public MessageResponse resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        auth.resetPassword(request);
        return new MessageResponse("Senha redefinida. Entre com a nova senha.");
    }

    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal AppUserDetails principal) {
        return UserResponse.from(auth.getById(principal.getId()));
    }

    @PostMapping("/change-password")
    public MessageResponse changePassword(@AuthenticationPrincipal AppUserDetails principal,
                                          @Valid @RequestBody ChangePasswordRequest request) {
        auth.changePassword(principal.getId(), request);
        return new MessageResponse("Senha alterada.");
    }
}
