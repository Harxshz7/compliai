package com.example.api.rule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.example.api.business.Business;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Unit tests for RuleEvaluator. No Spring context and no database: rules are
 * plain objects and the business profile is a plain entity.
 */
class RuleEvaluatorTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final RuleEvaluator evaluator = new RuleEvaluator(null, objectMapper);

    // ---------------------------------------------------------------- helpers

    private Business manufacturingBusiness() {
        Business business = new Business();
        business.setName("Pune Precision Works");
        business.setLegalType("Private Limited Company");
        business.setSector("Manufacturing");
        business.setEmployeeCount(42);
        business.setTurnoverRange("5-20 Cr");
        business.setState("Maharashtra");
        business.setDistrict("Pune");
        business.setGstin("27AAPFU0939F1ZV");
        business.setPan("AAPFU0939F");
        business.setUdyamNo("UDYAM-MH-01-1234567");
        business.setStatus("ACTIVE");
        return business;
    }

    private Rule rule(String code, String condition) {
        Rule rule = new Rule();
        rule.setId(UUID.randomUUID());
        rule.setCode(code);
        rule.setTitle("Rule " + code);
        rule.setCondition(condition);
        rule.setActive(true);
        return rule;
    }

    private boolean matches(String condition) {
        return evaluator.matches(rule("TEST", condition), manufacturingBusiness());
    }

    private boolean matchesCondition(String condition, Map<String, Object> profile) throws Exception {
        JsonNode node = objectMapper.readTree(condition);
        return evaluator.evaluateCondition(node, profile);
    }

    // ------------------------------------------------------- equality operators

    @Test
    void eqMatchesExactString() {
        assertThat(matches("{\"field\":\"sector\",\"operator\":\"eq\",\"value\":\"Manufacturing\"}")).isTrue();
    }

    @Test
    void eqRejectsDifferentString() {
        assertThat(matches("{\"field\":\"sector\",\"operator\":\"eq\",\"value\":\"Retail\"}")).isFalse();
    }

    @Test
    void eqMatchesNumber() {
        assertThat(matches("{\"field\":\"employeeCount\",\"operator\":\"eq\",\"value\":42}")).isTrue();
    }

    @Test
    void eqMatchesNumericValueWrittenAsText() {
        assertThat(matches("{\"field\":\"employeeCount\",\"operator\":\"eq\",\"value\":\"42\"}")).isTrue();
    }

    @Test
    void eqRejectsMissingField() {
        assertThat(matches("{\"field\":\"missingField\",\"operator\":\"eq\",\"value\":\"x\"}")).isFalse();
    }

    @Test
    void neqMatchesDifferentString() {
        assertThat(matches("{\"field\":\"sector\",\"operator\":\"neq\",\"value\":\"Retail\"}")).isTrue();
    }

    @Test
    void neqRejectsSameString() {
        assertThat(matches("{\"field\":\"sector\",\"operator\":\"neq\",\"value\":\"Manufacturing\"}")).isFalse();
    }

    @Test
    void neqMatchesMissingField() {
        assertThat(matches("{\"field\":\"missingField\",\"operator\":\"neq\",\"value\":\"x\"}")).isTrue();
    }

    // ----------------------------------------------------------- set operators

    @Test
    void inMatchesMemberOfList() {
        assertThat(matches("{\"field\":\"state\",\"operator\":\"in\",\"value\":[\"Maharashtra\",\"Karnataka\"]}"))
                .isTrue();
    }

    @Test
    void inRejectsNonMember() {
        assertThat(matches("{\"field\":\"state\",\"operator\":\"in\",\"value\":[\"Goa\",\"Karnataka\"]}")).isFalse();
    }

    @Test
    void inMatchesNumbers() {
        assertThat(matches("{\"field\":\"employeeCount\",\"operator\":\"in\",\"value\":[10,42,100]}")).isTrue();
    }

    @Test
    void inRejectsMissingField() {
        assertThat(matches("{\"field\":\"missingField\",\"operator\":\"in\",\"value\":[\"x\"]}")).isFalse();
    }

    @Test
    void notInMatchesNonMember() {
        assertThat(matches("{\"field\":\"state\",\"operator\":\"notIn\",\"value\":[\"Goa\"]}")).isTrue();
    }

    @Test
    void notInRejectsMember() {
        assertThat(matches("{\"field\":\"state\",\"operator\":\"notIn\",\"value\":[\"Maharashtra\"]}")).isFalse();
    }

    @Test
    void notInAcceptsSnakeCaseAlias() {
        assertThat(matches("{\"field\":\"state\",\"operator\":\"not_in\",\"value\":[\"Goa\"]}")).isTrue();
    }

    @Test
    void inWithoutArrayValueIsRejected() {
        assertThatThrownBy(() -> matches("{\"field\":\"state\",\"operator\":\"in\",\"value\":\"Maharashtra\"}"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("array");
    }

    // -------------------------------------------------------- numeric operators

    @Test
    void gtMatchesGreaterNumber() {
        assertThat(matches("{\"field\":\"employeeCount\",\"operator\":\"gt\",\"value\":40}")).isTrue();
    }

    @Test
    void gtRejectsEqualNumber() {
        assertThat(matches("{\"field\":\"employeeCount\",\"operator\":\"gt\",\"value\":42}")).isFalse();
    }

    @Test
    void gteMatchesEqualNumber() {
        assertThat(matches("{\"field\":\"employeeCount\",\"operator\":\"gte\",\"value\":42}")).isTrue();
    }

    @Test
    void gteRejectsSmallerNumber() {
        assertThat(matches("{\"field\":\"employeeCount\",\"operator\":\"gte\",\"value\":43}")).isFalse();
    }

    @Test
    void ltMatchesSmallerNumber() {
        assertThat(matches("{\"field\":\"employeeCount\",\"operator\":\"lt\",\"value\":50}")).isTrue();
    }

    @Test
    void ltRejectsEqualNumber() {
        assertThat(matches("{\"field\":\"employeeCount\",\"operator\":\"lt\",\"value\":42}")).isFalse();
    }

    @Test
    void lteMatchesEqualNumber() {
        assertThat(matches("{\"field\":\"employeeCount\",\"operator\":\"lte\",\"value\":42}")).isTrue();
    }

    @Test
    void lteRejectsLargerNumber() {
        assertThat(matches("{\"field\":\"employeeCount\",\"operator\":\"lte\",\"value\":41}")).isFalse();
    }

    @Test
    void numericOperatorsUseTurnoverBandLowerBound() {
        assertThat(matches("{\"field\":\"turnoverMinCr\",\"operator\":\"gte\",\"value\":5}")).isTrue();
        assertThat(matches("{\"field\":\"turnoverMinCr\",\"operator\":\"gte\",\"value\":20}")).isFalse();
    }

    @Test
    void numericOperatorOnNonNumericValueIsFalse() {
        assertThat(matches("{\"field\":\"sector\",\"operator\":\"gt\",\"value\":10}")).isFalse();
    }

    @Test
    void numericOperatorOnMissingFieldIsFalse() {
        assertThat(matches("{\"field\":\"employeeCount\",\"operator\":\"gt\",\"value\":10}")).isTrue();
        assertThat(matches("{\"field\":\"missingField\",\"operator\":\"lte\",\"value\":10}")).isFalse();
    }

    // -------------------------------------------------------- text operators

    @Test
    void containsMatchesSubstring() {
        assertThat(matches("{\"field\":\"sector\",\"operator\":\"contains\",\"value\":\"factur\"}")).isTrue();
    }

    @Test
    void containsRejectsAbsentSubstring() {
        assertThat(matches("{\"field\":\"sector\",\"operator\":\"contains\",\"value\":\"Retail\"}")).isFalse();
    }

    @Test
    void containsWorksOnCollections() throws Exception {
        Map<String, Object> profile = Map.of("tags", List.of("export", "msme"));
        assertThat(matchesCondition(
                "{\"field\":\"tags\",\"operator\":\"contains\",\"value\":\"export\"}", profile)).isTrue();
        assertThat(matchesCondition(
                "{\"field\":\"tags\",\"operator\":\"contains\",\"value\":\"import\"}", profile)).isFalse();
    }

    @Test
    void startsWithMatchesPrefix() {
        assertThat(matches("{\"field\":\"gstin\",\"operator\":\"startsWith\",\"value\":\"27\"}")).isTrue();
        assertThat(matches("{\"field\":\"gstin\",\"operator\":\"startsWith\",\"value\":\"29\"}")).isFalse();
    }

    @Test
    void endsWithMatchesSuffix() {
        assertThat(matches("{\"field\":\"gstin\",\"operator\":\"endsWith\",\"value\":\"1ZV\"}")).isTrue();
        assertThat(matches("{\"field\":\"gstin\",\"operator\":\"endsWith\",\"value\":\"1ZX\"}")).isFalse();
    }

    @Test
    void existsMatchesPresentField() {
        assertThat(matches("{\"field\":\"gstin\",\"operator\":\"exists\"}")).isTrue();
    }

    @Test
    void existsRejectsMissingField() {
        assertThat(matches("{\"field\":\"udyamNo\",\"operator\":\"exists\"}")).isTrue();
        assertThat(matches("{\"field\":\"missingField\",\"operator\":\"exists\"}")).isFalse();
    }

    @Test
    void existsRejectsNullAndBlankValues() {
        Business business = manufacturingBusiness();
        business.setGstin(null);
        business.setPan("   ");
        assertThat(evaluator.matches(rule("GST", "{\"field\":\"gstin\",\"operator\":\"exists\"}"), business))
                .isFalse();
        assertThat(evaluator.matches(rule("PAN", "{\"field\":\"pan\",\"operator\":\"exists\"}"), business))
                .isFalse();
    }

    @Test
    void notExistsInvertsExists() {
        Business business = manufacturingBusiness();
        business.setUdyamNo(null);
        assertThat(evaluator.matches(
                rule("UDYAM", "{\"field\":\"udyamNo\",\"operator\":\"notExists\"}"), business)).isTrue();
        assertThat(evaluator.matches(
                rule("UDYAM2", "{\"field\":\"udyamNo\",\"operator\":\"not_exists\"}"), business)).isTrue();
    }

    // ------------------------------------------------------------ nested logic

    @Test
    void allIsTrueWhenEveryClauseMatches() {
        String condition = """
                {"all":[
                  {"field":"sector","operator":"eq","value":"Manufacturing"},
                  {"field":"employeeCount","operator":"gte","value":10}
                ]}""";
        assertThat(matches(condition)).isTrue();
    }

    @Test
    void allIsFalseWhenOneClauseFails() {
        String condition = """
                {"all":[
                  {"field":"sector","operator":"eq","value":"Manufacturing"},
                  {"field":"employeeCount","operator":"gte","value":100}
                ]}""";
        assertThat(matches(condition)).isFalse();
    }

    @Test
    void anyIsTrueWhenOneClauseMatches() {
        String condition = """
                {"any":[
                  {"field":"sector","operator":"eq","value":"Retail"},
                  {"field":"state","operator":"eq","value":"Maharashtra"}
                ]}""";
        assertThat(matches(condition)).isTrue();
    }

    @Test
    void anyIsFalseWhenNoClauseMatches() {
        String condition = """
                {"any":[
                  {"field":"sector","operator":"eq","value":"Retail"},
                  {"field":"state","operator":"eq","value":"Goa"}
                ]}""";
        assertThat(matches(condition)).isFalse();
    }

    @Test
    void notInvertsASingleLeaf() {
        assertThat(matches("{\"not\":{\"field\":\"sector\",\"operator\":\"eq\",\"value\":\"Retail\"}}")).isTrue();
        assertThat(matches("{\"not\":{\"field\":\"sector\",\"operator\":\"eq\",\"value\":\"Manufacturing\"}}"))
                .isFalse();
    }

    @Test
    void notInvertsNestedAny() {
        String condition = """
                {"not":{"any":[
                  {"field":"sector","operator":"eq","value":"Retail"},
                  {"field":"state","operator":"eq","value":"Goa"}
                ]}}""";
        assertThat(matches(condition)).isTrue();
    }

    @Test
    void anyOfAllBranchesHandlesMixedNesting() {
        String condition = """
                {"any":[
                  {"all":[
                    {"field":"sector","operator":"eq","value":"Retail"},
                    {"field":"employeeCount","operator":"gte","value":10}
                  ]},
                  {"all":[
                    {"field":"sector","operator":"eq","value":"Manufacturing"},
                    {"field":"employeeCount","operator":"gte","value":20}
                  ]}
                ]}""";
        assertThat(matches(condition)).isTrue();
    }

    @Test
    void allWithNestedNotClause() {
        String condition = """
                {"all":[
                  {"field":"sector","operator":"eq","value":"Manufacturing"},
                  {"not":{"field":"state","operator":"in","value":["Goa","Bihar"]}}
                ]}""";
        assertThat(matches(condition)).isTrue();
    }

    @Test
    void deeplyNestedConditionsEvaluateCorrectly() {
        String condition = """
                {"all":[
                  {"any":[
                    {"field":"sector","operator":"in","value":["Manufacturing","Textiles"]},
                    {"field":"employeeCount","operator":"gt","value":500}
                  ]},
                  {"not":{"all":[
                    {"field":"turnoverMinCr","operator":"lt","value":5},
                    {"field":"udyamNo","operator":"notExists"}
                  ]}},
                  {"any":[
                    {"field":"gstin","operator":"exists"},
                    {"field":"pan","operator":"exists"}
                  ]}
                ]}""";
        assertThat(matches(condition)).isTrue();
    }

    @Test
    void deeplyNestedConditionFailsWhenInnerClauseFails() {
        String condition = """
                {"all":[
                  {"any":[
                    {"field":"sector","operator":"eq","value":"Retail"},
                    {"field":"employeeCount","operator":"gt","value":500}
                  ]},
                  {"field":"gstin","operator":"exists"}
                ]}""";
        assertThat(matches(condition)).isFalse();
    }

    @Test
    void emptyAllIsTrueAndEmptyAnyIsFalse() {
        assertThat(matches("{\"all\":[]}")).isTrue();
        assertThat(matches("{\"any\":[]}")).isFalse();
    }

    @Test
    void allMustBeAnArray() {
        assertThatThrownBy(() -> matches("{\"all\":{\"field\":\"sector\",\"operator\":\"eq\",\"value\":\"x\"}}"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("array");
    }

    // ----------------------------------------------------- evaluation and errors

    @Test
    void evaluateReturnsOnlyMatchingRulesInInputOrder() {
        Rule gst = rule("GST_RETURNS", "{\"field\":\"gstin\",\"operator\":\"exists\"}");
        Rule retail = rule("TRADE_LICENSE", "{\"field\":\"sector\",\"operator\":\"eq\",\"value\":\"Retail\"}");
        Rule factory = rule("FACTORY_LICENSE",
                "{\"field\":\"sector\",\"operator\":\"eq\",\"value\":\"Manufacturing\"}");

        List<Rule> matched = evaluator.evaluate(manufacturingBusiness(), List.of(gst, retail, factory));

        assertThat(matched).extracting(Rule::getCode)
                .containsExactly("GST_RETURNS", "FACTORY_LICENSE");
    }

    @Test
    void evaluateReturnsEmptyListWhenNothingMatches() {
        Rule retail = rule("TRADE_LICENSE", "{\"field\":\"sector\",\"operator\":\"eq\",\"value\":\"Retail\"}");
        assertThat(evaluator.evaluate(manufacturingBusiness(), List.of(retail))).isEmpty();
    }

    @Test
    void unknownOperatorIsRejected() {
        assertThatThrownBy(() -> matches("{\"field\":\"sector\",\"operator\":\"like\",\"value\":\"Man%\"}"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unknown operator");
    }

    @Test
    void malformedJsonConditionIsRejected() {
        assertThatThrownBy(() -> evaluator.parse("{not json"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("valid JSON");
    }

    @Test
    void conditionThatIsNotAnObjectIsRejected() throws Exception {
        JsonNode array = objectMapper.readTree("[]");
        assertThatThrownBy(() -> evaluator.evaluateCondition(array, Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void leafWithoutFieldOrOperatorIsRejected() {
        assertThatThrownBy(() -> matches("{\"field\":\"sector\"}"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("operator");
        assertThatThrownBy(() -> matches("{\"operator\":\"exists\"}"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("field");
    }

    @Test
    void turnoverBandLowerBoundIsParsed() {
        assertThat(RuleEvaluator.turnoverMinCr("0-5 Cr")).isZero();
        assertThat(RuleEvaluator.turnoverMinCr("5-20 Cr")).isEqualTo(5);
        assertThat(RuleEvaluator.turnoverMinCr("20-50 Cr")).isEqualTo(20);
        assertThat(RuleEvaluator.turnoverMinCr("500 Cr+")).isEqualTo(500);
        assertThat(RuleEvaluator.turnoverMinCr(null)).isNull();
        assertThat(RuleEvaluator.turnoverMinCr("unknown")).isNull();
    }
}
