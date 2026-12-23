package com.example.demo.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final JavaMailSender mailSender;

    @Autowired(required = false)
    public EmailService(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    public void sendEmail(String to, String subject, String body) {
        log.info("E-posta gönderiliyor: Kime: {}, Konu: {}", to, subject);
        
        if (mailSender == null) {
            log.warn("JavaMailSender konfigüre edilmemiş! E-posta gönderimi simüle ediliyor.");
            log.info("[E-posta Simülasyonu]\nKime: {}\nKonu: {}\nİçerik: \n{}", to, subject, body);
            return;
        }

        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setTo(to);
            message.setSubject(subject);
            message.setText(body);
            mailSender.send(message);
            log.info("E-posta başarıyla gönderildi: {}", to);
        } catch (Exception e) {
            log.error("E-posta gönderimi sırasında hata oluştu! Alıcı: {}, Hata: {}", to, e.getMessage());
        }
    }
}
