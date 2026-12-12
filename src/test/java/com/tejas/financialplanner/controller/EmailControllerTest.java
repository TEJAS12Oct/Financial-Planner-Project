package com.tejas.financialplanner.controller;

import com.tejas.financialplanner.exception.ApiExceptionHandler;
import com.tejas.financialplanner.util.Masking;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tejas.financialplanner.TestSettings;
import com.tejas.financialplanner.exception.MailDeliveryException;
import com.tejas.financialplanner.service.mail.ReportMailer;
import com.tejas.financialplanner.security.BodyLimitFilter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@Import(WebTestConfig.class)
@WebMvcTest(EmailController.class)
class EmailControllerTest {

    private static final String API = "/api/tejas-financial-planner";

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private ReportMailer mailer;

    @Test
    void smtpStatusMasksAnEmailUsernameAndOmitsPasswordDetails() throws Exception {
        when(mailer.status()).thenReturn(new ReportMailer.Status(true, "smtp.example.test", 587,
                "reports@example.com", true));

        mvc.perform(get(API + "/smtp-status").header("X-API-Key", TestSettings.API_KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.smtp.configured").value(true))
                .andExpect(jsonPath("$.smtp.user").value("re***@example.com"))
                .andExpect(jsonPath("$.smtp.password_set").value(true))
                .andExpect(jsonPath("$.smtp.password_length_after_space_removal").doesNotExist());

        when(mailer.status()).thenReturn(new ReportMailer.Status(false, "", 587, "apikey", false));
        mvc.perform(get(API + "/smtp-status").header("X-API-Key", TestSettings.API_KEY))
                .andExpect(jsonPath("$.smtp.user").value("apikey"));
    }

    @Test
    void testEmailAcceptsEitherField() throws Exception {
        send("{\"email\":\"someone@example.com\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.email_status.message").value("Test email accepted by SMTP server"))
                .andExpect(jsonPath("$.email_status.error").doesNotExist());
        verify(mailer).sendTest("someone@example.com");
        send("{\"to_email\":\"other@example.com\",\"email\":\"x@example.com\"}").andExpect(status().isOk());
        verify(mailer).sendTest("other@example.com");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"'{bad'|invalid request payload", "'[]'|invalid request payload",
        "'{}'|to_email or email is required", "'{\"email\":\"  \"}'|to_email or email is required"})
    void testEmailRejectsBadRequests(String body, String message) throws Exception {
        send(body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(message));
    }

    @Test
    void testEmailEmptyBodyIsRejected() throws Exception {
        mvc.perform(post(API + "/test-email").header("X-API-Key", TestSettings.API_KEY))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testEmailFailureReturnsTheStage() throws Exception {
        doThrow(new MailDeliveryException("send SMTP test message: rejected", null)).when(mailer).sendTest(anyString());
        send("{\"email\":\"someone@example.com\"}").andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("FP_EMAIL_001"))
                .andExpect(jsonPath("$.message").value("Test email could not be sent"))
                .andExpect(jsonPath("$.data.email_status.sent").value(false))
                .andExpect(jsonPath("$.data.email_status.error").value("send SMTP test message: rejected"));

        doThrow(new MailDeliveryException(" ", null)).when(mailer).sendTest(anyString());
        send("{\"email\":\"someone@example.com\"}")
                .andExpect(jsonPath("$.data.email_status.message").value("SMTP email sending failed"));
    }

    @Test
    void unknownRoutesAndWrongMethodsKeepTheirStatus() throws Exception {
        mvc.perform(get(API + "/nope").header("X-API-Key", TestSettings.API_KEY)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FP_404"));
        mvc.perform(post(API + "/smtp-status").header("X-API-Key", TestSettings.API_KEY))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    void exceptionHandlerMapsBodyProblems() {
        ApiExceptionHandler handler = new ApiExceptionHandler();
        MockHttpInputMessage input = new MockHttpInputMessage(new byte[0]);

        assertThat(handler.unreadable(new HttpMessageNotReadableException("x",
                new BodyLimitFilter.RequestTooLargeException(), input)).getStatusCode().value()).isEqualTo(413);
        assertThat(handler.unreadable(new HttpMessageNotReadableException("x", input)).getBody().message())
                .isEqualTo("Unable to read request payload");
        assertThat(ApiExceptionHandler.standardCode(415)).isEqualTo("UNSUPPORTED_MEDIA_TYPE");
        assertThat(ApiExceptionHandler.standardMessage(415)).isEqualTo("unsupported content type");
        assertThat(ApiExceptionHandler.standardCode(400)).isEqualTo("VAL_001");
        assertThat(ApiExceptionHandler.standardMessage(400)).isEqualTo("invalid request");
        assertThat(ApiExceptionHandler.standardCode(503)).isEqualTo("FP_INTERNAL_500");
        assertThat(ApiExceptionHandler.standardMessage(503)).isEqualTo("An unexpected internal error occurred");
    }

    @Test
    void maskingHidesPhoneAndEmail() {
        assertThat(Masking.phone(null)).isEqualTo("****");
        assertThat(Masking.phone(" 123 ")).isEqualTo("****");
        assertThat(Masking.phone("12345")).isEqualTo("*2345");
        assertThat(Masking.email("a@example.com")).isEqualTo("a***@example.com");
        assertThat(Masking.email("ab@example.com")).isEqualTo("a***@example.com");
        assertThat(Masking.email("@example.com")).isEqualTo("****");
        assertThat(Masking.email("no-at")).isEqualTo("****");
        assertThat(Masking.email(null)).isEqualTo("****");
    }

    private org.springframework.test.web.servlet.ResultActions send(String body) throws Exception {
        return mvc.perform(post(API + "/test-email").header("X-API-Key", TestSettings.API_KEY)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
