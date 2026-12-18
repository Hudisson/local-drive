package com.hudisson.localdrive.dto;

import com.hudisson.localdrive.entity.UserAccount;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank(message = "Informe seu nome.")
            @Size(max = 120, message = "O nome deve ter no maximo 120 caracteres.")
            String name,

            @NotBlank(message = "Informe seu e-mail.")
            @Email(message = "Informe um e-mail valido.")
            @Size(max = 254, message = "O e-mail deve ter no maximo 254 caracteres.")
            String email,

            @NotBlank(message = "Informe uma senha.")
            @Size(min = 8, max = 72, message = "A senha deve ter entre 8 e 72 caracteres.")
            String password) {
    }

    public record EmailRequest(
            @NotBlank(message = "Informe seu e-mail.")
            @Email(message = "Informe um e-mail valido.")
            String email) {
    }

    public record LoginRequest(
            @NotBlank(message = "Informe seu e-mail.")
            @Email(message = "Informe um e-mail valido.")
            String email,

            @NotBlank(message = "Informe sua senha.")
            String password) {
    }

    public record TokenRequest(
            @NotBlank(message = "Token nao informado.")
            String token) {
    }

    public record ResetPasswordRequest(
            @NotBlank(message = "Token nao informado.")
            String token,

            @NotBlank(message = "Informe a nova senha.")
            @Size(min = 8, max = 72, message = "A senha deve ter entre 8 e 72 caracteres.")
            String newPassword) {
    }

    public record ChangePasswordRequest(
            @NotBlank(message = "Informe a senha atual.")
            String currentPassword,

            @NotBlank(message = "Informe a nova senha.")
            @Size(min = 8, max = 72, message = "A senha deve ter entre 8 e 72 caracteres.")
            String newPassword) {
    }

    public record MessageResponse(String message) {
    }

    public record UserResponse(
            Long id,
            String name,
            String email,
            String role,
            String status,
            long quotaBytes,
            long usedBytes) {

        public static UserResponse from(UserAccount user) {
            return new UserResponse(
                    user.getId(),
                    user.getName(),
                    user.getEmail(),
                    user.getRole().name(),
                    user.getStatus().name(),
                    user.getQuotaBytes(),
                    user.getUsedBytes());
        }
    }
}
