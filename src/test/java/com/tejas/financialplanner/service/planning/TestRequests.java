package com.tejas.financialplanner.service.planning;

import com.tejas.financialplanner.dto.request.FinancialPlannerRequest;
import com.tejas.financialplanner.exception.RequestParseException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

/** Synthetic request builders for tests. No real customer data. */
public final class TestRequests {

    public static final ObjectMapper MAPPER = new ObjectMapper();
    public static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    /** Fixed "today" for all date rules in tests. */
    public static final LocalDate TODAY = LocalDate.of(2026, 12, 12);
    public static final Clock CLOCK = Clock.fixed(TODAY.atTime(12, 0).atZone(ZONE).toInstant(), ZONE);

    private TestRequests() {
    }

    /** A valid single-customer request with one short goal. */
    public static ObjectNode validSingle() {
        return json("""
                {"goal_selection_mode":"short","full_name":"Sample User","contact":"9000000001",
                 "email":"sample.user@example.com","dob":"15/03/1990","city":"Sample City",
                 "marital_status":"single","dependents":"0","children_count":"0","spouse_income":"0",
                 "risk_appetite":"medium","investment_experience":"Intermediate",
                 "existing_life_term":"no","existing_health":"no","existing_critical":"no","existing_personal":"no",
                 "existing_life_term_cover":"0","existing_health_cover":"0","existing_critical_cover":"0",
                 "existing_personal_cover":"0",
                 "monthly_income":"100000","monthly_expenses":"40000","monthly_savings":"30000",
                 "selected_goals_json":[{"key":"car_purchase","label":"Car Purchase","type":"short",
                   "timeline":"3 Years","amount":1000000,"years":3}]}
                """);
    }

    /** A valid married request with one child and a long goal. */
    public static ObjectNode validMarried() {
        ObjectNode node = validSingle();
        node.put("goal_selection_mode", "long");
        node.put("marital_status", "married");
        node.put("spouse_dob", "20/08/1991");
        node.put("spouse_income", "50000");
        node.put("children_count", "1");
        node.put("child_1_name", "Child One");
        node.put("child_1_dob", "10/06/2018");
        node.put("dependents", "1");
        node.set("selected_goals_json", jsonValue("""
                [{"key":"retirement","label":"Retirement Planning","type":"long","timeline":"25 Years",
                  "amount":20000000,"years":25}]"""));
        return node;
    }

    /** A valid instant-flow request: no family or insurance details. */
    public static ObjectNode validInstant() {
        return json("""
                {"goal_selection_mode":"instant","full_name":"Sample User","contact":"9000000001",
                 "email":"sample.user@example.com","dob":"15/03/1990","city":"Sample City",
                 "risk_appetite":"low","investment_experience":"Beginner",
                 "monthly_income":"70000","monthly_expenses":"30000","monthly_savings":"30000",
                 "selected_goals_json":[{"key":"iphone","label":"Phone","type":"instant",
                   "timeline":"12 Months","amount":90000,"months":12}]}
                """);
    }

    public static ObjectNode json(String text) {
        try {
            return (ObjectNode) MAPPER.readTree(text);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException(e);
        }
    }

    public static JsonNode jsonValue(String text) {
        try {
            return MAPPER.readTree(text);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException(e);
        }
    }

    public static FinancialPlannerRequest parse(JsonNode node) throws RequestParseException {
        return new RequestParser(MAPPER, CLOCK).parse(node.toString().getBytes(StandardCharsets.UTF_8));
    }

    public static FinancialPlannerRequest parseAndNormalize(JsonNode node) throws RequestParseException {
        FinancialPlannerRequest request = parse(node);
        new RequestNormalizer().normalize(request);
        return request;
    }
}
