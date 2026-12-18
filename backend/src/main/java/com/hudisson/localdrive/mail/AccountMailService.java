package com.hudisson.localdrive.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class AccountMailService {

    private static final Logger log = LoggerFactory.getLogger(AccountMailService.class);

    private final JavaMailSender mailSender;
    private final String from;
    private final String baseUrl;

    public AccountMailService(
            JavaMailSender mailSender,
            @Value("${app.mail.from:no-reply@local-drive.local}") String from,
            @Value("${app.base-url:http://localhost:8080}") String baseUrl) {
        this.mailSender = mailSender;
        this.from = from;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    public void sendEmailConfirmation(String name, String email, String token) {
        send(email,
                "Confirme seu e-mail no Local Drive",
                "Ola, " + name + "!\n\n"
                        + "Para ativar sua conta no Local Drive, acesse o link abaixo:\n"
                        + baseUrl + "/confirm-email?token=" + token + "\n\n"
                        + "O link vale por 24 horas e so pode ser usado uma vez.\n"
                        + "Se voce nao criou esta conta, ignore este e-mail.");
    }

    public void sendPasswordReset(String name, String email, String token) {
        send(email,
                "Recuperacao de senha do Local Drive",
                "Ola, " + name + "!\n\n"
                        + "Para definir uma nova senha, acesse o link abaixo:\n"
                        + baseUrl + "/reset-password?token=" + token + "\n\n"
                        + "O link vale por 60 minutos e so pode ser usado uma vez.\n"
                        + "Se voce nao pediu a recuperacao, ignore este e-mail.");
    }

    public void sendPasswordChanged(String name, String email) {
        send(email,
                "Sua senha do Local Drive foi alterada",
                "Ola, " + name + "!\n\n"
                        + "A senha da sua conta no Local Drive acabou de ser alterada.\n"
                        + "Se nao foi voce, recupere o acesso pela opcao de esqueci minha senha.");
    }

    private void send(String to, String subject, String text) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(to);
            message.setSubject(subject);
            message.setText(text);
            mailSender.send(message);
        } catch (RuntimeException ex) {
            // Nao revelar falha de envio nas respostas publicas; o usuario pode reenviar.
            log.error("Falha ao enviar e-mail para {}: {}", to, ex.getMessage());
        }
    }
}
