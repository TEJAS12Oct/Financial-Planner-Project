package com.tejas.financialplanner.service.report;

import com.tejas.financialplanner.dto.request.FinancialPlannerRequest;
import com.tejas.financialplanner.service.planning.RequestNormalizer;
import com.tejas.financialplanner.exception.RequestParseException;
import com.tejas.financialplanner.service.planning.RequestParser;
import com.tejas.financialplanner.validation.RequestValidator;
import com.tejas.financialplanner.exception.ValidationException;
import org.springframework.stereotype.Component;

/** Turns a raw request body into a normalized, validated request. */
@Component
public class ReportRequests {

    static final String INVALID_PAYLOAD = "Invalid financial planner request payload";

    private final RequestParser parser;
    private final RequestNormalizer normalizer;
    private final RequestValidator validator;

    public ReportRequests(RequestParser parser, RequestNormalizer normalizer, RequestValidator validator) {
        this.parser = parser;
        this.normalizer = normalizer;
        this.validator = validator;
    }

    /** The request is invalid; the message is safe to return to the client. */
    public static final class InvalidRequestException extends RuntimeException {
        public InvalidRequestException(String message) {
            super(message);
        }
    }

    public FinancialPlannerRequest read(byte[] body) {
        if (body == null || body.length == 0) {
            throw new InvalidRequestException(INVALID_PAYLOAD);
        }
        try {
            FinancialPlannerRequest request = parser.parse(body);
            normalizer.normalize(request);
            validator.validate(request);
            return request;
        } catch (RequestParseException | ValidationException e) {
            throw new InvalidRequestException(e.getMessage());
        }
    }
}
