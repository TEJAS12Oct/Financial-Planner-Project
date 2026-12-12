package com.tejas.financialplanner.controller;

import com.tejas.financialplanner.dto.response.ApiResponse;
import com.tejas.financialplanner.util.Masking;
import com.tejas.financialplanner.exception.MailDeliveryException;
import com.tejas.financialplanner.service.mail.ReportMailer;
import com.tejas.financialplanner.util.ErrorClassifier;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** SMTP diagnostics, restricted by API key and IP allow-list. */
@RestController
@RequestMapping("/api/tejas-financial-planner")
@Tag(name = "Email", description = "SMTP diagnostics.")
public class EmailController {

    private final ReportMailer mailer;
    private final ObjectMapper mapper;

    public EmailController(ReportMailer mailer, ObjectMapper mapper) {
        this.mailer = mailer;
        this.mapper = mapper;
    }

    @Operation(operationId = "get_financial_planner_smtp_status", summary = "Show SMTP configuration status")
    @GetMapping(value = "/smtp-status", produces = MediaType.APPLICATION_JSON_VALUE)
    public SmtpStatusResponse smtpStatus() {
        ReportMailer.Status status = mailer.status();
        String user = status.user().contains("@") ? Masking.email(status.user()) : status.user();
        return new SmtpStatusResponse(true, new SmtpStatus(status.configured(), status.host(), status.port(), user,
                status.passwordSet()));
    }

    @Operation(operationId = "post_financial_planner_test_email", summary = "Send a test email")
    @PostMapping(value = "/test-email", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> testEmail(@RequestBody(required = false) byte[] body) {
        JsonNode root;
        try {
            root = body == null || body.length == 0 ? null : mapper.readTree(body);
        } catch (IOException e) {
            root = null;
        }
        if (root == null || !root.isObject()) {
            return ResponseEntity.badRequest().body(ApiResponse.error("VAL_001", "invalid request payload"));
        }
        String to = root.path("to_email").asText("").trim();
        if (to.isEmpty()) {
            to = root.path("email").asText("").trim();
        }
        if (to.isEmpty()) {
            return ResponseEntity.badRequest().body(ApiResponse.error("VAL_001", "to_email or email is required"));
        }
        try {
            mailer.sendTest(to);
        } catch (MailDeliveryException e) {
            String message = e.getMessage() == null || e.getMessage().isBlank()
                    ? "SMTP email sending failed" : e.getMessage();
            return ResponseEntity.internalServerError().body(ApiResponse.error(ErrorClassifier.EMAIL,
                    "Test email could not be sent",
                    Map.of("email_status", new EmailStatus(false, message, message))));
        }
        return ResponseEntity.ok(Map.of("success", true,
                "email_status", new EmailStatus(true, "Test email accepted by SMTP server", null)));
    }

    public record SmtpStatusResponse(boolean success, SmtpStatus smtp) {
    }

    /** SMTP settings without the password: only whether one is set. */
    @JsonPropertyOrder({"configured", "host", "port", "user", "password_set"})
    public record SmtpStatus(boolean configured, String host, int port, String user,
                             @JsonProperty("password_set") boolean passwordSet) {
    }

    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_EMPTY)
    @JsonPropertyOrder({"sent", "message", "error"})
    public record EmailStatus(boolean sent, String message, String error) {
    }
}
