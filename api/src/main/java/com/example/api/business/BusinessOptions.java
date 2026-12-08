package com.example.api.business;

import java.util.List;

/**
 * Allowed values for the dropdowns on the onboarding wizard.
 */
public final class BusinessOptions {

    public static final List<String> LEGAL_TYPES = List.of(
            "Proprietorship",
            "Partnership",
            "Limited Liability Partnership",
            "Private Limited Company",
            "Public Limited Company",
            "One Person Company",
            "Trust",
            "Society",
            "Other");

    public static final List<String> SECTORS = List.of(
            "Agriculture",
            "Automotive",
            "Construction",
            "Education",
            "Financial Services",
            "Food & Beverage",
            "Healthcare",
            "Hospitality",
            "Information Technology",
            "Logistics",
            "Manufacturing",
            "Pharmaceuticals",
            "Professional Services",
            "Real Estate",
            "Retail",
            "Textiles",
            "Tourism",
            "Utilities",
            "Wholesale",
            "Other");

    public static final List<String> TURNOVER_RANGES = List.of(
            "0-5 Cr",
            "5-20 Cr",
            "20-50 Cr",
            "50-100 Cr",
            "100-500 Cr",
            "500 Cr+");

    private BusinessOptions() {
    }
}
