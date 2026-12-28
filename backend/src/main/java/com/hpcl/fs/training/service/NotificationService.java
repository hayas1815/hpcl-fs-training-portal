package com.hpcl.fs.training.service;

import com.hpcl.fs.training.domain.Employee;
import com.hpcl.fs.training.domain.NotificationRecord;
import com.hpcl.fs.training.domain.TrainingSession;
import com.hpcl.fs.training.repository.NotificationRecordRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Properties;

@Service
public class NotificationService {
    private final NotificationRecordRepository repository;

    @Value("${app.mail.enabled:false}") private boolean mailEnabled;
    @Value("${app.mail.from:no-reply@hpcl.local}") private String mailFrom;
    @Value("${app.mail.host:localhost}") private String host;
    @Value("${app.mail.port:25}") private int port;
    @Value("${app.mail.username:}") private String username;
    @Value("${app.mail.password:}") private String password;
    @Value("${app.mail.start-tls-enabled:false}") private boolean startTls;
    @Value("${app.mail.ssl-enabled:false}") private boolean ssl;

    public NotificationService(NotificationRecordRepository repository) {
        this.repository = repository;
    }

    public record NotificationDto(String id, String employeeNo, String recipientEmail, String sessionId,
                                  String notificationType, String subject, String deliveryStatus,
                                  String errorMessage, String createdAt, String deliveredAt) {}

    public List<NotificationDto> review() {
        return repository.findAllByOrderByCreatedAtDesc().stream().map(r -> new NotificationDto(
                r.getId(), r.getEmployeeNo(), r.getRecipientEmail(), r.getSessionId(), r.getNotificationType(),
                r.getSubject(), r.getDeliveryStatus(), r.getErrorMessage(),
                r.getCreatedAt() == null ? null : r.getCreatedAt().toString(),
                r.getDeliveredAt() == null ? null : r.getDeliveredAt().toString())).toList();
    }

    public void assigned(TrainingSession session, Employee employee) {
        send(session, employee, "ASSIGNED", "Training session assigned: " + TrainingCatalog.displayName(session.getTrainingType(), session.getCustomTrainingName()),
                sessionMessage(session, employee, "assigned as a participant"));
    }

    public void updated(TrainingSession session, Employee employee) {
        send(session, employee, "UPDATED", "Training session updated: " + TrainingCatalog.displayName(session.getTrainingType(), session.getCustomTrainingName()),
                sessionMessage(session, employee, "updated"));
    }

    public void removed(TrainingSession session, Employee employee) {
        send(session, employee, "REMOVED", "Removed from training session: " + TrainingCatalog.displayName(session.getTrainingType(), session.getCustomTrainingName()),
                "You have been removed from the following training session:\n\n" + sessionSummary(session));
    }

    private void send(TrainingSession session, Employee employee, String type, String subject, String body) {
        NotificationRecord record = new NotificationRecord();
        record.setEmployeeNo(employee.getEmpNo());
        record.setRecipientEmail(employee.getEmail());
        record.setSessionId(session.getId());
        record.setNotificationType(type);
        record.setSubject(subject);
        repository.save(record);

        if (!mailEnabled) {
            record.setDeliveryStatus("PENDING_SMTP");
            record.setErrorMessage("SMTP mail is not enabled. Configure app.mail settings before production delivery.");
            repository.save(record);
            return;
        }

        try {
            JavaMailSender sender = buildSender();
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(mailFrom); message.setTo(employee.getEmail()); message.setSubject(subject); message.setText(body);
            sender.send(message);
            record.setDeliveryStatus("DELIVERED");
            record.setDeliveredAt(java.time.LocalDateTime.now());
            record.setErrorMessage(null);
        } catch (Exception ex) {
            record.setDeliveryStatus("FAILED");
            record.setErrorMessage(ex.getClass().getSimpleName() + ": " + ex.getMessage());
        }
        repository.save(record);
    }

    /**
     * Emails a password reset link to the F&S officer. Returns true only when SMTP is enabled and
     * the message was accepted; when false the caller can show the demo reset link instead.
     */
    public boolean sendPasswordReset(String recipientEmail, String fullName, String username, String resetLink) {
        if (!mailEnabled || recipientEmail == null || recipientEmail.isBlank()) {
            return false;
        }
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(mailFrom);
            message.setTo(recipientEmail.trim());
            message.setSubject("HPCL F&S Training Portal – password reset");
            message.setText("Dear " + (fullName == null || fullName.isBlank() ? "F&S Officer" : fullName) + ",\n\n"
                    + "A password reset was requested for the F&S Officer account '" + username + "'.\n"
                    + "Use the link below to set a new password:\n" + resetLink + "\n\n"
                    + "This link is valid for a limited time and can be used only once. "
                    + "If you did not request this, you can ignore this email.");
            buildSender().send(message);
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    private JavaMailSenderImpl buildSender() {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(host); sender.setPort(port);
        if (username != null && !username.isBlank()) { sender.setUsername(username); sender.setPassword(password); }
        Properties props = sender.getJavaMailProperties();
        props.put("mail.smtp.auth", username != null && !username.isBlank());
        props.put("mail.smtp.starttls.enable", Boolean.toString(startTls));
        props.put("mail.smtp.ssl.enable", Boolean.toString(ssl));
        props.put("mail.smtp.connectiontimeout", "10000");
        props.put("mail.smtp.timeout", "10000");
        return sender;
    }

    private String sessionMessage(TrainingSession session, Employee employee, String action) {
        return "Dear " + employee.getName() + ",\n\nYou are " + action + " for the following training session:\n\n"
                + sessionSummary(session) + "\nParticipant link:\n" + sessionLink(session);
    }

    private String sessionSummary(TrainingSession session) {
        DateTimeFormatter df = DateTimeFormatter.ofPattern("dd-MMM-yyyy");
        String trainers = session.getTrainers().isEmpty() ? "Not assigned" :
                session.getTrainers().stream().map(t -> t.getTrainerName()).toList().toString();
        return "Training: " + TrainingCatalog.displayName(session.getTrainingType(), session.getCustomTrainingName()) + "\n"
                + "Session code: " + session.getSessionCode() + "\n"
                + "From: " + session.getDateFrom().format(df) + "\n"
                + "To: " + session.getDateTo().format(df) + "\n"
                + "Duration: " + session.getDuration() + " (" + session.getTrainingHours() + " hours)\n"
                + "Venue: " + session.getVenue() + "\n"
                + "Trainer(s): " + trainers;
    }

    private String sessionLink(TrainingSession session) {
        return "/participant/" + session.getAccessToken();
    }
}
