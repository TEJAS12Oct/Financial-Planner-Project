package com.tejas.financialplanner.service.planning;

import com.tejas.financialplanner.dto.request.ChildDetail;
import com.tejas.financialplanner.dto.request.FinancialPlannerRequest;
import com.tejas.financialplanner.dto.request.InsuranceType;
import com.tejas.financialplanner.dto.request.RequestField;
import com.tejas.financialplanner.dto.request.SelectedGoal;
import com.tejas.financialplanner.exception.RequestParseException;
import com.tejas.financialplanner.util.DateHelper;
import com.tejas.financialplanner.util.NumberHelper;
import com.tejas.financialplanner.util.TextHelper;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Turns a raw JSON request body into a {@link FinancialPlannerRequest},
 * following these rules:
 * <ul>
 *   <li>duplicate JSON keys are rejected at any depth;</li>
 *   <li>numeric fields accept a number or a string;</li>
 *   <li>{@code selected_goals_json} may be an array or a stringified array;</li>
 *   <li>children are read from {@code child_N_name}/{@code child_N_dob}, with
 *       {@code child_name}/{@code child_dob} as aliases for child 1;</li>
 *   <li>spouse and child ages are derived from their dates of birth.</li>
 * </ul>
 * Field names are matched exactly (case-sensitive).
 */
@Component
public class RequestParser {

    static final String GOALS_FIELD = "selected_goals_json";
    private static final Pattern CHILD_FIELD = Pattern.compile("^child_([1-9][0-9]*)_(name|dob)$");

    private final ObjectMapper mapper;
    private final Clock clock;

    public RequestParser(ObjectMapper mapper, Clock clock) {
        this.mapper = mapper;
        this.clock = clock;
    }

    public FinancialPlannerRequest parse(byte[] body) throws RequestParseException {
        rejectDuplicateKeys(body);
        JsonNode root = readTree(body);
        if (!root.isObject()) {
            throw new RequestParseException("request payload must be a JSON object");
        }

        JsonNode goalsNode = root.get(GOALS_FIELD);
        if (goalsNode == null || goalsNode.isNull()) {
            throw new RequestParseException("selected_goals_json is required");
        }

        FinancialPlannerRequest request = new FinancialPlannerRequest();
        readTextFields(root, request);
        readInsuranceFlags(root, request);
        request.setChildren(readChildren(root));
        deriveAges(request);
        request.setSelectedGoals(readGoals(goalsNode));
        return request;
    }

    private JsonNode readTree(byte[] body) throws RequestParseException {
        try {
            JsonNode root = mapper.readTree(body);
            if (root == null || root.isMissingNode()) {
                throw new RequestParseException("Invalid financial planner request payload");
            }
            return root;
        } catch (IOException invalidJson) {
            throw new RequestParseException("Invalid financial planner request payload");
        }
    }

    /** The same key twice in one object is an error. */
    private void rejectDuplicateKeys(byte[] body) throws RequestParseException {
        try (JsonParser parser = mapper.getFactory().createParser(body)) {
            Deque<Set<String>> objects = new ArrayDeque<>();
            for (JsonToken token = parser.nextToken(); token != null; token = parser.nextToken()) {
                switch (token) {
                    case START_OBJECT -> objects.push(new HashSet<>());
                    case END_OBJECT -> objects.pop();
                    case FIELD_NAME -> {
                        String key = parser.currentName();
                        if (!objects.peek().add(key)) {
                            throw new RequestParseException(
                                    "duplicate JSON field \"" + key + "\" is not allowed");
                        }
                    }
                    default -> {
                        // Values and arrays carry no keys.
                    }
                }
            }
        } catch (IOException invalidJson) {
            throw new RequestParseException("Invalid financial planner request payload");
        }
    }

    /**
     * Reads every text field. Errors are reported for the alphabetically first
     * bad field, so the same request always reports the same error.
     */
    private void readTextFields(JsonNode root, FinancialPlannerRequest request) throws RequestParseException {
        Map<String, RequestField> byName = new TreeMap<>();
        for (RequestField field : RequestField.values()) {
            byName.put(field.jsonName(), field);
        }
        for (Map.Entry<String, RequestField> entry : byName.entrySet()) {
            JsonNode node = root.get(entry.getKey());
            RequestField field = entry.getValue();
            if (node == null || node.isNull()) {
                continue;
            }
            if (node.isTextual()) {
                request.set(field, node.asText());
            } else if (field.numeric()) {
                request.set(field, numericText(node));
            } else {
                throw new RequestParseException(entry.getKey() + " must be a string");
            }
        }
    }

    /** A non-string numeric field as text, in short form: 1000000 becomes "1e+06". */
    private static String numericText(JsonNode node) {
        if (node.isNumber()) {
            return NumberHelper.formatDefault(node.doubleValue());
        }
        if (node.isBoolean()) {
            return node.asText();
        }
        // Objects and arrays become non-numeric text and fail validation as "must be numeric".
        return node.toString();
    }

    private static void readInsuranceFlags(JsonNode root, FinancialPlannerRequest request) {
        for (InsuranceType type : InsuranceType.values()) {
            JsonNode node = root.get(type.flagName());
            if (node == null || node.isNull()) {
                continue;
            }
            Object value;
            if (node.isBoolean()) {
                value = node.booleanValue();
            } else if (node.isNumber()) {
                value = node.doubleValue();
            } else if (node.isTextual()) {
                value = node.asText();
            } else {
                value = FinancialPlannerRequest.UNSUPPORTED_FLAG_VALUE;
            }
            request.setInsuranceFlag(type, value);
        }
    }

    private static List<ChildDetail> readChildren(JsonNode root) throws RequestParseException {
        Map<Integer, String[]> children = new TreeMap<>();

        String aliasName = childText(root, "child_name", "child_name must be a string");
        String aliasDob = childText(root, "child_dob", "child_dob must be a string in DD/MM/YYYY format");
        if (aliasName != null || aliasDob != null) {
            children.put(1, new String[] {TextHelper.trim(aliasName), TextHelper.trim(aliasDob)});
        }

        Iterator<String> names = root.fieldNames();
        while (names.hasNext()) {
            String key = names.next();
            Matcher matcher = CHILD_FIELD.matcher(key);
            if (!matcher.matches()) {
                continue;
            }
            int index = childIndex(matcher.group(1));
            String[] child = children.computeIfAbsent(index, i -> new String[] {"", ""});
            boolean isName = "name".equals(matcher.group(2));
            if (isName) {
                if (index == 1 && !child[0].isEmpty() && "child_1_name".equals(key)) {
                    throw new RequestParseException("use either child_name or child_1_name, not both");
                }
                child[0] = TextHelper.trim(childText(root, key, key + " must be a string"));
            } else {
                if (index == 1 && !child[1].isEmpty() && "child_1_dob".equals(key)) {
                    throw new RequestParseException("use either child_dob or child_1_dob, not both");
                }
                child[1] = TextHelper.trim(childText(root, key, key + " must be a string in DD/MM/YYYY format"));
            }
        }

        List<ChildDetail> result = new ArrayList<>();
        children.forEach((index, child) -> result.add(new ChildDetail(index, child[0], child[1], 0)));
        return result;
    }

    private static int childIndex(String digits) {
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException tooLarge) {
            return Integer.MAX_VALUE;
        }
    }

    /** A child field's text; null when absent. JSON null reads as "". */
    private static String childText(JsonNode root, String key, String error) throws RequestParseException {
        JsonNode node = root.get(key);
        if (node == null) {
            return null;
        }
        if (node.isNull()) {
            return "";
        }
        if (!node.isTextual()) {
            throw new RequestParseException(error);
        }
        return node.asText();
    }

    private void deriveAges(FinancialPlannerRequest request) {
        LocalDate today = LocalDate.now(clock);
        DateHelper.parseDdMmYyyy(TextHelper.trim(request.get(RequestField.SPOUSE_DOB)))
                .ifPresent(dob -> request.setSpouseAge(Integer.toString(DateHelper.ageOn(dob, today))));

        List<ChildDetail> withAges = new ArrayList<>();
        for (ChildDetail child : request.children()) {
            int age = DateHelper.parseDdMmYyyy(TextHelper.trim(child.dob()))
                    .map(dob -> DateHelper.ageOn(dob, today))
                    .orElse(child.age());
            withAges.add(new ChildDetail(child.index(), child.name(), child.dob(), age));
        }
        request.setChildren(withAges);
    }

    private List<SelectedGoal> readGoals(JsonNode node) throws RequestParseException {
        if (node.isTextual()) {
            String prefix = "selected_goals_json must be a valid stringified JSON array: ";
            JsonNode inner;
            try {
                inner = mapper.readTree(node.asText());
            } catch (IOException invalidJson) {
                throw new RequestParseException(prefix + "invalid JSON");
            }
            return goalsFromArray(inner, prefix);
        }
        return goalsFromArray(node, "selected_goals_json must be a JSON array or stringified JSON array: ");
    }

    private static List<SelectedGoal> goalsFromArray(JsonNode node, String errorPrefix) throws RequestParseException {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return new ArrayList<>();
        }
        if (!node.isArray()) {
            throw new RequestParseException(errorPrefix + "expected an array of goal objects");
        }
        List<SelectedGoal> goals = new ArrayList<>();
        for (JsonNode element : node) {
            try {
                goals.add(SelectedGoalReader.read(element));
            } catch (RequestParseException invalidGoal) {
                throw new RequestParseException(errorPrefix + invalidGoal.getMessage());
            }
        }
        return goals;
    }
}
