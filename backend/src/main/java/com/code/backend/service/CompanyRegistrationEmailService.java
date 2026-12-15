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
}
