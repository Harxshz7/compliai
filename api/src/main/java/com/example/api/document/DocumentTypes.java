package com.example.api.document;

import java.util.Locale;
import java.util.Map;

/** Maps upload document types to the canonical types the AI service accepts. */
public final class DocumentTypes {

    public static final String GST_CERTIFICATE = "gst_certificate";
    public static final String PAN = "pan";
    public static final String UDYAM = "udyam";
    public static final String INCORPORATION_CERTIFICATE = "incorporation_certificate";
    public static final String TRADE_LICENCE = "trade_licence";

    private static final Map<String, String> ALIASES = Map.ofEntries(
            Map.entry("gst", GST_CERTIFICATE),
            Map.entry("gst_certificate", GST_CERTIFICATE),
            Map.entry("gst certificate", GST_CERTIFICATE),
            Map.entry("gstin", GST_CERTIFICATE),
            Map.entry("pan", PAN),
            Map.entry("pan_card", PAN),
            Map.entry("pan card", PAN),
            Map.entry("udyam", UDYAM),
            Map.entry("udyam_registration", UDYAM),
            Map.entry("udyam registration", UDYAM),
            Map.entry("udyam_certificate", UDYAM),
            Map.entry("udyam certificate", UDYAM),
            Map.entry("incorporation", INCORPORATION_CERTIFICATE),
            Map.entry("incorporation_certificate", INCORPORATION_CERTIFICATE),
            Map.entry("incorporation certificate", INCORPORATION_CERTIFICATE),
            Map.entry("certificate_of_incorporation", INCORPORATION_CERTIFICATE),
            Map.entry("certificate of incorporation", INCORPORATION_CERTIFICATE),
            Map.entry("coi", INCORPORATION_CERTIFICATE),
            Map.entry("trade_licence", TRADE_LICENCE),
            Map.entry("trade licence", TRADE_LICENCE),
            Map.entry("trade_license", TRADE_LICENCE),
            Map.entry("trade license", TRADE_LICENCE));

    private DocumentTypes() {
    }

    /**
     * Returns a canonical type when one matches, otherwise the cleaned input
     * lower-cased so the AI service can report it as unsupported.
     */
    public static String canonicalize(String value) {
        if (value == null) {
            return "";
        }
        String key = value.trim().toLowerCase(Locale.ROOT).replace('-', '_');
        key = key.replaceAll("\\s+", " ");
        String canonical = ALIASES.get(key);
        if (canonical != null) {
            return canonical;
        }
        return ALIASES.getOrDefault(key.replace('_', ' '), key);
    }

    public static boolean isSupported(String canonical) {
        return switch (canonical) {
            case GST_CERTIFICATE, PAN, UDYAM, INCORPORATION_CERTIFICATE, TRADE_LICENCE -> true;
            default -> false;
        };
    }
}
