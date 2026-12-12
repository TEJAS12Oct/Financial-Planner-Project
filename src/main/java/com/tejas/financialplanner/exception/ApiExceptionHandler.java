package com.tejas.financialplanner.exception;

import com.tejas.financialplanner.util.ErrorClassifier;
import com.tejas.financialplanner.dto.response.ApiResponse;
import com.tejas.financialplanner.util.UserIds;
import com.tejas.financialplanner.service.report.ReportRequests;
import com.tejas.financialplanner.security.BodyLimitFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps exceptions to the API error envelope; unexpected errors never reveal details. */
@RestControllerAdvice
public class ApiExceptionHandler {

    static final String INTERNAL_CODE = "FP_INTERNAL_500";
    static final String INTERNAL_MESSAGE = "An unexpected internal error occurred";
    private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ReportRequests.InvalidRequestException.class)
    ResponseEntity<ApiResponse> invalidRequest(ReportRequests.InvalidRequestException e) {
        return ResponseEntity.badRequest().body(ApiResponse.error("VAL_001", e.getMessage()));
    }

    @ExceptionHandler(UserIds.InvalidUserIdException.class)
    ResponseEntity<ApiResponse> invalidUser(UserIds.InvalidUserIdException e) {
        return ResponseEntity.badRequest().body(ApiResponse.error(UserIds.CODE, e.getMessage()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse> unreadable(HttpMessageNotReadableException e) {
        if (e.getCause() instanceof BodyLimitFilter.RequestTooLargeException) {
            return ResponseEntity.status(413).body(ApiResponse.error("REQUEST_TOO_LARGE",
                    "request body is too large"));
        }
        return ResponseEntity.badRequest().body(ApiResponse.error("VAL_001", "Unable to read request payload"));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiResponse> unexpected(Exception e) {
        if (e instanceof ErrorResponse standard) {
            // Spring MVC errors (unknown route, wrong method, bad media type) keep their status and headers.
            HttpStatusCode status = standard.getStatusCode();
            return ResponseEntity.status(status).headers(standard.getHeaders())
                    .body(ApiResponse.error(standardCode(status.value()), standardMessage(status.value())));
        }
        LOG.error("unhandled request error: {}", ErrorClassifier.cause(e));
        return ResponseEntity.internalServerError().body(ApiResponse.error(INTERNAL_CODE, INTERNAL_MESSAGE));
    }

    public static String standardCode(int status) {
        return switch (status) {
            case 404 -> "FP_404";
            case 405 -> "METHOD_NOT_ALLOWED";
            case 415 -> "UNSUPPORTED_MEDIA_TYPE";
            default -> status >= 500 ? INTERNAL_CODE : "VAL_001";
        };
    }

    public static String standardMessage(int status) {
        return switch (status) {
            case 404 -> "route not found";
            case 405 -> "method not allowed";
            case 415 -> "unsupported content type";
            default -> status >= 500 ? INTERNAL_MESSAGE : "invalid request";
        };
    }
}
