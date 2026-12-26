package com.example.api.department;

import java.util.Locale;
import java.util.Optional;

/**
 * Review departments. An application belongs to the department of its rule and
 * is only visible to officers and heads of that department.
 */
public enum Department {

    GST("GST", "GST"),
    INCOME_TAX("INCOME_TAX", "Income Tax"),
    EPFO("EPFO", "EPFO"),
    ESIC("ESIC", "ESIC"),
    FACTORY("FACTORY", "Factory Safety"),
    POLLUTION("POLLUTION", "Pollution Control"),
    MSME("MSME", "MSME"),
    FIRE("FIRE", "Fire Safety"),
    MCA("MCA", "Corporate Affairs"),
    PROFESSIONAL_TAX("PROFESSIONAL_TAX", "Professional Tax"),
    DGFT("DGFT", "Import and Export"),
    MUNICIPAL("MUNICIPAL", "Municipal"),
    FSSAI("FSSAI", "Food Safety"),
    DRUGS("DRUGS", "Drug Control");

    private final String code;
    private final String label;

    Department(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String code() {
        return code;
    }

    public String label() {
        return label;
    }

    public static Optional<Department> fromCode(String code) {
        if (code == null || code.isBlank()) {
            return Optional.empty();
        }
        String normalized = code.trim().toUpperCase(Locale.ROOT);
        for (Department department : values()) {
            if (department.code.equals(normalized)) {
                return Optional.of(department);
            }
        }
        return Optional.empty();
    }

    /** Department that owns a rule from the rules catalogue. */
    public static Optional<Department> forRuleCode(String ruleCode) {
        if (ruleCode == null) {
            return Optional.empty();
        }
        return switch (ruleCode.trim().toUpperCase(Locale.ROOT)) {
            case "GST_RETURNS" -> Optional.of(GST);
            case "TDS_RETURNS" -> Optional.of(INCOME_TAX);
            case "PF_REGISTRATION" -> Optional.of(EPFO);
            case "ESI_REGISTRATION" -> Optional.of(ESIC);
            case "FACTORY_LICENSE" -> Optional.of(FACTORY);
            case "POLLUTION_CONSENT" -> Optional.of(POLLUTION);
            case "MSME_UDYAM" -> Optional.of(MSME);
            case "FIRE_SAFETY" -> Optional.of(FIRE);
            case "COMPANIES_ANNUAL_FILING" -> Optional.of(MCA);
            case "PROFESSIONAL_TAX" -> Optional.of(PROFESSIONAL_TAX);
            case "IMPORT_EXPORT_CODE" -> Optional.of(DGFT);
            case "TRADE_LICENSE" -> Optional.of(MUNICIPAL);
            case "FSSAI_LICENSE" -> Optional.of(FSSAI);
            case "DRUG_LICENSE" -> Optional.of(DRUGS);
            default -> Optional.empty();
        };
    }

    public static String labelFor(String code) {
        return fromCode(code).map(Department::label).orElse(code);
    }
}
