package com.code.backend.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class CompanyRegistrationEmailService {

    private final JavaMailSender mailSender;
    private final String senderAddress;

    public CompanyRegistrationEmailService(
            JavaMailSender mailSender,
            @Value("${spring.mail.username}") String senderAddress) {
        this.mailSender = mailSender;
        this.senderAddress = senderAddress;
    }

    public void sendOtp(String recipient, String otp) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(senderAddress);
        message.setTo(recipient);
        message.setSubject("Your WarrantyHub email verification code");
        message.setText("""
                Welcome to WarrantyHub.

                Your email verification code is: %s

                This code expires in 1 minute. Do not share it with anyone.
                If you did not request this code, you can ignore this email.
                """.formatted(otp));
        mailSender.send(message);
    }

    public void sendCustomerRegistrationOtp(String recipient, String otp) {
        sendCustomerOtp(
                recipient,
                otp,
                "Your WarrantyHub customer email verification code",
                "Verify your WarrantyHub customer email address."
        );
    }

    public void sendCustomerPasswordSetupOtp(String recipient, String otp) {
        sendCustomerOtp(
                recipient,
                otp,
                "Your WarrantyHub customer password setup code",
                "Set a password for your WarrantyHub customer account."
        );
    }

    private void sendCustomerOtp(
            String recipient,
            String otp,
            String subject,
            String purpose) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(senderAddress);
        message.setTo(recipient);
        message.setSubject(subject);
        message.setText("""
                %s

                Your email verification code is: %s

                This code expires in 5 minutes. Do not share it with anyone.
                If you did not request this code, you can ignore this email.
                """.formatted(purpose, otp));
        mailSender.send(message);
    }

    public void sendPasswordResetOtp(String recipient, String otp) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(senderAddress);
        message.setTo(recipient);
        message.setSubject("Your WarrantyHub password reset code");
        message.setText("""
                A password reset was requested for your WarrantyHub account.

                Your password reset code is: %s

                This code expires in 5 minutes. Do not share it with anyone.
                If you did not request this code, you can ignore this email.
                """.formatted(otp));
        mailSender.send(message);
    }

    public void sendPasswordChangedNotification(String recipient) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(senderAddress);
        message.setTo(recipient);
        message.setSubject("Your WarrantyHub password was changed");
        message.setText("""
                The password for your WarrantyHub company account was changed
                successfully.

                If you did not make this change, contact WarrantyHub support.
                """);
        mailSender.send(message);
    }
}
