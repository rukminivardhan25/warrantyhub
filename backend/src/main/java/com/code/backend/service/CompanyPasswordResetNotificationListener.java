package com.code.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class CompanyPasswordResetNotificationListener {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(
                    CompanyPasswordResetNotificationListener.class);

    private final CompanyRegistrationEmailService emailService;

    public CompanyPasswordResetNotificationListener(
            CompanyRegistrationEmailService emailService) {
        this.emailService = emailService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void sendPasswordChangedNotification(
            CompanyPasswordChangedEvent event) {
        try {
            emailService.sendPasswordChangedNotification(event.email());
        } catch (MailException exception) {
            LOGGER.error(
                    "Password-reset confirmation email failed for companyId={} ({})",
                    event.companyId(),
                    exception.getClass().getSimpleName()
            );
        }
    }
}
