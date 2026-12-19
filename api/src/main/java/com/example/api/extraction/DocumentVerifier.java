package com.example.api.extraction;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.example.api.business.Business;
import com.example.api.business.BusinessRepository;
import com.example.api.checklist.Checklist;
import com.example.api.checklist.ChecklistItem;
import com.example.api.checklist.ChecklistItemRepository;
import com.example.api.checklist.ChecklistRepository;
import com.example.api.config.VerificationProperties;
import com.example.api.document.Document;
import com.example.api.document.DocumentTypes;
import com.example.api.document.DocumentVerificationStatus;

/**
 * Checks extracted fields: format (regex), expiry date, and name/ID match
 * against the linked business profile. Also flags fields whose confidence is
 * below the configured threshold.
 */
@Component
public class DocumentVerifier {

    private static final Pattern GSTIN =
            Pattern.compile("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$");
    private static final Pattern PAN =
            Pattern.compile("^[A-Z]{5}[0-9]{4}[A-Z]$");
    private static final Pattern UDYAM =
            Pattern.compile("^UDYAM-[A-Z]{2}-[0-9]{2}-[0-9]{7}$");
    private static final Pattern CIN =
            Pattern.compile("^[LU][0-9]{5}[A-Z]{2}[0-9]{4}[A-Z]{3}[0-9]{6}$");
    private static final Pattern LICENCE_NUMBER =
            Pattern.compile("^[A-Za-z0-9][A-Za-z0-9\\-/. ]{1,}$");

    private static final Set<String> LEGAL_SUFFIX_TOKENS = Set.of(
            "private", "pvt", "limited", "ltd", "llp", "company", "co",
            "corporation", "incorporated", "inc");

    private final VerificationProperties properties;
    private final ChecklistItemRepository checklistItemRepository;
    private final ChecklistRepository checklistRepository;
    private final BusinessRepository businessRepository;

    public DocumentVerifier(VerificationProperties properties,
            ChecklistItemRepository checklistItemRepository,
            ChecklistRepository checklistRepository,
            BusinessRepository businessRepository) {
        this.properties = properties;
        this.checklistItemRepository = checklistItemRepository;
        this.checklistRepository = checklistRepository;
        this.businessRepository = businessRepository;
    }

    public record VerificationResult(String status, List<String> reasons) {
    }

    public VerificationResult verify(Document document, String canonicalType,
            Map<String, Object> fields, Map<String, Double> confidence) {
        List<String> reasons = new ArrayList<>();
        Map<String, Object> safeFields = fields == null ? Map.of() : fields;

        if (!DocumentTypes.isSupported(canonicalType)) {
            reasons.add("unsupported_document_type: no verification rules for '" + canonicalType + "'");
        } else {
            checkFormat(canonicalType, safeFields, reasons);
        }

        checkExpiry(document, safeFields, reasons);
        checkBusinessMatch(document, canonicalType, safeFields, reasons);
        checkConfidence(safeFields, confidence, reasons);

        String status = reasons.isEmpty()
                ? DocumentVerificationStatus.VERIFIED
                : DocumentVerificationStatus.NEEDS_REVIEW;
        return new VerificationResult(status, reasons);
    }

    // ------------------------------------------------------------------ format

    private void checkFormat(String canonicalType, Map<String, Object> fields, List<String> reasons) {
        String idField = switch (canonicalType) {
            case DocumentTypes.GST_CERTIFICATE -> "gstin";
            case DocumentTypes.PAN -> "pan";
            case DocumentTypes.UDYAM -> "udyam_number";
            case DocumentTypes.INCORPORATION_CERTIFICATE -> "cin";
            case DocumentTypes.TRADE_LICENCE -> "licence_number";
            default -> null;
        };
        Pattern pattern = switch (canonicalType) {
            case DocumentTypes.GST_CERTIFICATE -> GSTIN;
            case DocumentTypes.PAN -> PAN;
            case DocumentTypes.UDYAM -> UDYAM;
            case DocumentTypes.INCORPORATION_CERTIFICATE -> CIN;
            case DocumentTypes.TRADE_LICENCE -> LICENCE_NUMBER;
            default -> null;
        };
        if (idField != null && pattern != null) {
            String value = text(fields, idField);
            if (value == null) {
                reasons.add("format: " + idField + " is missing");
            } else if (!pattern.matcher(value).matches()) {
                reasons.add("format: " + idField + " '" + value + "' does not match the expected format");
            }
        }

        for (String dateField : List.of(
                "registration_date", "date_of_incorporation",
                "incorporation_date", "issue_date", "expiry_date")) {
            String value = text(fields, dateField);
            if (value != null && parseDate(value) == null) {
                reasons.add("format: " + dateField + " '" + value + "' is not a valid date");
            }
        }
    }

    // ------------------------------------------------------------------ expiry

    private void checkExpiry(Document document, Map<String, Object> fields, List<String> reasons) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        LocalDate extractedExpiry = parseDate(text(fields, "expiry_date"));
        if (extractedExpiry != null && extractedExpiry.isBefore(today)) {
            reasons.add("expired: document expired on " + extractedExpiry);
        }

        LocalDate documentExpiry = document.getExpiryDate();
        if (documentExpiry != null && documentExpiry.isBefore(today)
                && (extractedExpiry == null || !documentExpiry.equals(extractedExpiry))) {
            reasons.add("expired: document expiry date " + documentExpiry + " is in the past");
        }
    }

    // ---------------------------------------------------------- business match

    private void checkBusinessMatch(Document document, String canonicalType,
            Map<String, Object> fields, List<String> reasons) {
        if (!DocumentTypes.isSupported(canonicalType)) {
            return;
        }
        Business business = resolveBusiness(document, canonicalType, fields);
        if (business == null) {
            reasons.add("business_match: no single business profile found to compare");
            return;
        }

        String[] idNames = idFieldsFor(canonicalType);
        String extractedId = text(fields, idNames[0]);
        String profileId = profileIdFor(business, canonicalType);
        if (extractedId != null && profileId != null) {
            if (!extractedId.equalsIgnoreCase(profileId)) {
                reasons.add("business_id_mismatch: extracted " + idNames[0] + " '" + extractedId
                        + "' does not match business profile '" + profileId + "'");
            }
        } else if (extractedId == null && idNames[0] != null) {
            reasons.add("business_match: extracted " + idNames[0] + " is missing");
        } else if (extractedId != null && profileId == null && idNames[1] != null) {
            reasons.add("business_match: business profile has no " + idNames[1]);
        }

        List<String> extractedNames = extractedNamesFor(canonicalType, fields);
        if (extractedNames.isEmpty()) {
            reasons.add("business_match: no name field extracted");
        } else if (business.getName() != null
                && extractedNames.stream().noneMatch(name -> namesMatch(name, business.getName()))) {
            reasons.add("business_name_mismatch: extracted name '" + extractedNames.get(0)
                    + "' does not match business profile '" + business.getName() + "'");
        }
    }

    private Business resolveBusiness(Document document, String canonicalType,
            Map<String, Object> fields) {
        if (document.getChecklistItemId() != null) {
            Optional<ChecklistItem> item = checklistItemRepository.findById(document.getChecklistItemId());
            if (item.isPresent()) {
                Optional<Checklist> checklist = checklistRepository.findById(item.get().getChecklistId());
                if (checklist.isPresent()) {
                    Optional<Business> business = businessRepository.findById(checklist.get().getBusinessId());
                    if (business.isPresent()) {
                        return business.get();
                    }
                }
            }
        }

        List<Business> businesses = businessRepository.findByTenantId(document.getTenantId());
        if (businesses.size() == 1) {
            return businesses.get(0);
        }
        if (businesses.size() > 1) {
            String extractedId = text(fields, idFieldsFor(canonicalType)[0]);
            if (extractedId != null) {
                List<Business> matches = businesses.stream()
                        .filter(b -> extractedId.equalsIgnoreCase(profileIdFor(b, canonicalType)))
                        .toList();
                if (matches.size() == 1) {
                    return matches.get(0);
                }
            }
        }
        return null;
    }

    /** Returns {fieldName, profileFieldLabel}; nulls when the profile stores no such ID. */
    private static String[] idFieldsFor(String canonicalType) {
        return switch (canonicalType) {
            case DocumentTypes.GST_CERTIFICATE -> new String[] { "gstin", "gstin" };
            case DocumentTypes.PAN -> new String[] { "pan", "pan" };
            case DocumentTypes.UDYAM -> new String[] { "udyam_number", "udyamNo" };
            default -> new String[] { null, null };
        };
    }

    private static String profileIdFor(Business business, String canonicalType) {
        return switch (canonicalType) {
            case DocumentTypes.GST_CERTIFICATE -> business.getGstin();
            case DocumentTypes.PAN -> business.getPan();
            case DocumentTypes.UDYAM -> business.getUdyamNo();
            default -> null;
        };
    }

    private static List<String> extractedNamesFor(String canonicalType, Map<String, Object> fields) {
        List<String> candidates = new ArrayList<>();
        List<String> keys = switch (canonicalType) {
            case DocumentTypes.GST_CERTIFICATE -> List.of("legal_name", "trade_name");
            case DocumentTypes.PAN -> List.of("name");
            case DocumentTypes.UDYAM -> List.of("enterprise_name", "owner_name");
            case DocumentTypes.INCORPORATION_CERTIFICATE -> List.of("company_name");
            case DocumentTypes.TRADE_LICENCE -> List.of("business_name", "trade_name");
            default -> List.of();
        };
        for (String key : keys) {
            String value = text(fields, key);
            if (value != null) {
                candidates.add(value);
            }
        }
        return candidates;
    }

    static boolean namesMatch(String extracted, String profileName) {
        String a = normalizeName(extracted);
        String b = normalizeName(profileName);
        if (a.isEmpty() || b.isEmpty()) {
            return false;
        }
        return a.equals(b) || a.contains(b) || b.contains(a);
    }

    private static String normalizeName(String value) {
        if (value == null) {
            return "";
        }
        String lower = value.toLowerCase(Locale.ROOT).replace("&", " and ");
        lower = lower.replaceAll("[^a-z0-9]+", " ").trim();
        StringBuilder builder = new StringBuilder();
        for (String token : lower.split("\\s+")) {
            if (token.isEmpty() || LEGAL_SUFFIX_TOKENS.contains(token)) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(' ');
            }
            builder.append(token);
        }
        return builder.toString();
    }

    // -------------------------------------------------------------- confidence

    private void checkConfidence(Map<String, Object> fields, Map<String, Double> confidence,
            List<String> reasons) {
        double threshold = properties.confidenceThreshold();
        for (Map.Entry<String, Object> entry : fields.entrySet()) {
            Object value = entry.getValue();
            if (value == null || (value instanceof String s && s.isBlank())) {
                continue;
            }
            Double raw = confidence == null ? null : confidence.get(entry.getKey());
            double score = raw == null ? 0.0 : raw;
            if (score < threshold) {
                reasons.add(String.format(Locale.ROOT,
                        "low_confidence: %s (%.2f < %.2f)", entry.getKey(), score, threshold));
            }
        }
    }

    // ----------------------------------------------------------------- helpers

    private static String text(Map<String, Object> fields, String key) {
        if (key == null || fields == null) {
            return null;
        }
        Object value = fields.get(key);
        if (value == null) {
            return null;
        }
        String text = value.toString().trim();
        return text.isEmpty() ? null : text;
    }

    private static LocalDate parseDate(String value) {
        if (value == null) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException ex) {
            return null;
        }
    }
}
