package com.example.api.rule;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

import com.example.api.business.Business;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Evaluates rule conditions against a business profile.
 * <p>
 * A condition is a JSON object in one of two forms:
 * <ul>
 *   <li>Composite: {@code {"all":[...]}}, {@code {"any":[...]}} or
 *       {@code {"not":{...}}}, nested freely.</li>
 *   <li>Leaf: {@code {"field":"sector","operator":"eq","value":"Retail"}}.</li>
 * </ul>
 * Supported operators: eq, neq, in, notIn, gt, gte, lt, lte, contains, exists,
 * notExists, startsWith, endsWith.
 */
@Service
public class RuleEvaluator {

    private static final Pattern LEADING_NUMBER = Pattern.compile("^(\\d+)");

    private final RuleRepository ruleRepository;
    private final ObjectMapper objectMapper;

    public RuleEvaluator(RuleRepository ruleRepository, ObjectMapper objectMapper) {
        this.ruleRepository = ruleRepository;
        this.objectMapper = objectMapper;
    }

    /** Returns the active rules that match the business profile. */
    public List<Rule> evaluate(Business business) {
        return evaluate(business, ruleRepository.findByActiveTrueOrderByCodeAsc());
    }

    /** Evaluates against an explicit rule list; useful for tests. */
    public List<Rule> evaluate(Business business, List<Rule> rules) {
        Map<String, Object> profile = profileOf(business);
        return rules.stream()
                .filter(rule -> matches(rule, profile))
                .toList();
    }

    public boolean matches(Rule rule, Business business) {
        return matches(rule, profileOf(business));
    }

    public boolean matches(Rule rule, Map<String, Object> profile) {
        return evaluateCondition(parse(rule.getCondition()), profile);
    }

    public JsonNode parse(String condition) {
        try {
            JsonNode node = objectMapper.readTree(condition);
            if (node == null || !node.isObject()) {
                throw new IllegalArgumentException("Condition must be a JSON object");
            }
            return node;
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Condition is not valid JSON", ex);
        }
    }

    public boolean evaluateCondition(JsonNode condition, Map<String, Object> profile) {
        if (condition == null || !condition.isObject()) {
            throw new IllegalArgumentException("Condition must be a JSON object");
        }

        if (condition.has("all")) {
            JsonNode clauses = condition.get("all");
            requireArray(clauses, "all");
            for (JsonNode clause : clauses) {
                if (!evaluateCondition(clause, profile)) {
                    return false;
                }
            }
            return true;
        }
        if (condition.has("any")) {
            JsonNode clauses = condition.get("any");
            requireArray(clauses, "any");
            for (JsonNode clause : clauses) {
                if (evaluateCondition(clause, profile)) {
                    return true;
                }
            }
            return false;
        }
        if (condition.has("not")) {
            return !evaluateCondition(condition.get("not"), profile);
        }

        String field = requireText(condition, "field");
        String operator = normalize(requireText(condition, "operator"));
        JsonNode expected = condition.get("value");
        Object actual = profile.get(field);

        return switch (operator) {
            case "eq" -> equalsValue(actual, expected);
            case "neq" -> !equalsValue(actual, expected);
            case "in" -> inSet(actual, expected, "in");
            case "notin" -> !inSet(actual, expected, "notIn");
            case "gt" -> isGreater(actual, expected);
            case "gte" -> isGreaterOrEqual(actual, expected);
            case "lt" -> isLess(actual, expected);
            case "lte" -> isLessOrEqual(actual, expected);
            case "contains" -> contains(actual, expected);
            case "exists" -> exists(actual);
            case "notexists" -> !exists(actual);
            case "startswith" -> actual instanceof String s && expected != null
                    && expected.isTextual() && s.startsWith(expected.asText());
            case "endswith" -> actual instanceof String s && expected != null
                    && expected.isTextual() && s.endsWith(expected.asText());
            default -> throw new IllegalArgumentException("Unknown operator: " + operator);
        };
    }

    /** Flattens the fields of a business profile for condition evaluation. */
    public Map<String, Object> profileOf(Business business) {
        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("name", business.getName());
        profile.put("legalType", business.getLegalType());
        profile.put("sector", business.getSector());
        profile.put("employeeCount", business.getEmployeeCount());
        profile.put("turnoverRange", business.getTurnoverRange());
        profile.put("turnoverMinCr", turnoverMinCr(business.getTurnoverRange()));
        profile.put("state", business.getState());
        profile.put("district", business.getDistrict());
        profile.put("gstin", business.getGstin());
        profile.put("pan", business.getPan());
        profile.put("udyamNo", business.getUdyamNo());
        profile.put("status", business.getStatus());
        return profile;
    }

    /** Lower bound of a turnover band in crore, e.g. "5-20 Cr" is 5. */
    static Integer turnoverMinCr(String range) {
        if (range == null || range.isBlank()) {
            return null;
        }
        Matcher matcher = LEADING_NUMBER.matcher(range.trim());
        if (!matcher.find()) {
            return null;
        }
        try {
            return Integer.valueOf(matcher.group(1));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String requireText(JsonNode node, String key) {
        JsonNode value = node.get(key);
        if (value == null || !value.isTextual() || value.asText().isBlank()) {
            throw new IllegalArgumentException("Condition is missing '" + key + "'");
        }
        return value.asText();
    }

    private static void requireArray(JsonNode node, String key) {
        if (!node.isArray()) {
            throw new IllegalArgumentException("'" + key + "' must be an array");
        }
    }

    private static String normalize(String operator) {
        return operator.trim().toLowerCase(Locale.ROOT).replace("_", "");
    }

    private static boolean exists(Object actual) {
        if (actual == null) {
            return false;
        }
        if (actual instanceof String s) {
            return !s.isBlank();
        }
        return true;
    }

    private static boolean equalsValue(Object actual, JsonNode expected) {
        if (expected == null || expected.isNull()) {
            return actual == null;
        }
        if (actual == null) {
            return false;
        }
        if (expected.isArray() || expected.isObject()) {
            return false;
        }
        if (actual instanceof Number) {
            BigDecimal left = toDecimal(actual);
            BigDecimal right = decimalOf(expected);
            return left != null && right != null && left.compareTo(right) == 0;
        }
        if (actual instanceof Boolean b) {
            return expected.isBoolean() && b == expected.asBoolean();
        }
        if (actual instanceof String s) {
            if (expected.isNumber()) {
                BigDecimal left = toDecimal(s);
                BigDecimal right = toDecimal(expected.asText());
                if (left != null && right != null) {
                    return left.compareTo(right) == 0;
                }
            }
            return expected.isTextual() && s.equals(expected.asText());
        }
        return actual.toString().equals(expected.asText());
    }

    private static boolean inSet(Object actual, JsonNode expected, String operator) {
        if (expected == null || !expected.isArray()) {
            throw new IllegalArgumentException("Operator '" + operator + "' needs an array value");
        }
        for (JsonNode candidate : expected) {
            if (equalsValue(actual, candidate)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isGreater(Object actual, JsonNode expected) {
        Integer result = compareValues(actual, expected);
        return result != null && result > 0;
    }

    private static boolean isGreaterOrEqual(Object actual, JsonNode expected) {
        Integer result = compareValues(actual, expected);
        return result != null && result >= 0;
    }

    private static boolean isLess(Object actual, JsonNode expected) {
        Integer result = compareValues(actual, expected);
        return result != null && result < 0;
    }

    private static boolean isLessOrEqual(Object actual, JsonNode expected) {
        Integer result = compareValues(actual, expected);
        return result != null && result <= 0;
    }

    /** Numeric comparison; returns null when either side is not numeric. */
    private static Integer compareValues(Object actual, JsonNode expected) {
        if (expected == null || expected.isNull()) {
            return null;
        }
        BigDecimal left = toDecimal(actual);
        BigDecimal right = decimalOf(expected);
        if (left == null || right == null) {
            return null;
        }
        return left.compareTo(right);
    }

    private static boolean contains(Object actual, JsonNode expected) {
        if (actual == null || expected == null || expected.isNull()) {
            return false;
        }
        if (actual instanceof String s) {
            return expected.isTextual() && s.contains(expected.asText());
        }
        if (actual instanceof Collection<?> values) {
            for (Object value : values) {
                if (equalsValue(value, expected)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static BigDecimal decimalOf(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isNumber()) {
            return node.decimalValue();
        }
        if (node.isTextual()) {
            return toDecimal(node.asText());
        }
        return null;
    }

    private static BigDecimal toDecimal(Object value) {
        if (value == null) {
            return null;
        }
        try {
            if (value instanceof BigDecimal decimal) {
                return decimal;
            }
            return new BigDecimal(value.toString().trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
