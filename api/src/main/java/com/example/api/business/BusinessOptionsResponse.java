package com.example.api.business;

import java.util.List;

/**
 * Values the onboarding wizard offers in its dropdowns. Serving them keeps the
 * UI and the server-side validation from drifting apart.
 */
public record BusinessOptionsResponse(
        List<String> legalTypes,
        List<String> sectors,
        List<String> turnoverRanges) {

    public static BusinessOptionsResponse current() {
        return new BusinessOptionsResponse(
                BusinessOptions.LEGAL_TYPES,
                BusinessOptions.SECTORS,
                BusinessOptions.TURNOVER_RANGES);
    }
}
