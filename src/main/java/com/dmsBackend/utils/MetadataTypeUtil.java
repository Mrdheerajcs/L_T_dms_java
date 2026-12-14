package com.dmsBackend.utils;

import com.dmsBackend.response.DocumentSaveRequest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Set;

/**
 * 🆕 Checks that a metadata value fits its type and writes it in one standard form.
 * Types: STRING, INTEGER, FLOAT, DATE.   (Values are still stored as text in the same column,
 * so the existing search keeps working. Dates are stored as yyyy-MM-dd.)
 */
public final class MetadataTypeUtil {

    public static final Set<String> TYPES = Set.of("STRING", "INTEGER", "FLOAT", "DATE");
    private static final DateTimeFormatter DMY_SLASH = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DMY_DASH = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    private MetadataTypeUtil() {
    }

    /** blank or unknown type -> STRING is NOT accepted silently: unknown type is an error */
    public static String cleanType(String type) {
        if (type == null || type.isBlank()) return "STRING";
        String t = type.trim().toUpperCase();
        if (!TYPES.contains(t)) {
            throw new IllegalArgumentException("Unknown metadata type \"" + type + "\". Use String, Integer, Float or Date.");
        }
        return t;
    }

    /** returns the value in its standard form, or throws IllegalArgumentException */
    public static String normalize(String key, String type, String value) {
        String t = cleanType(type);
        if (value == null || value.isBlank()) return value;
        String v = value.trim();
        try {
            switch (t) {
                case "INTEGER":
                    return Long.toString(Long.parseLong(v));
                case "FLOAT": {
                    BigDecimal d = new BigDecimal(v);
                    return d.toPlainString();
                }
                case "DATE":
                    return parseDate(v).toString();
                default:
                    return value;
            }
        } catch (NumberFormatException | DateTimeParseException e) {
            throw new IllegalArgumentException("Metadata \"" + key + "\": \"" + value + "\" is not a valid "
                    + t.toLowerCase() + (t.equals("DATE") ? " (use yyyy-MM-dd)" : "") + ".");
        }
    }

    private static LocalDate parseDate(String v) {
        if (v.matches("\\d{4}-\\d{2}-\\d{2}")) return LocalDate.parse(v);
        if (v.matches("\\d{2}/\\d{2}/\\d{4}")) return LocalDate.parse(v, DMY_SLASH);
        if (v.matches("\\d{2}-\\d{2}-\\d{4}")) return LocalDate.parse(v, DMY_DASH);
        throw new DateTimeParseException("bad date", v, 0);
    }

    /** 🆕 same check for the metadata of every file in the request */
    public static void prepareFiles(List<DocumentSaveRequest.FilePathVersion> files) {
        if (files == null) return;
        for (DocumentSaveRequest.FilePathVersion f : files) {
            if (f != null) prepare(f.getMetadata());
        }
    }

    /**
     * For the document save / update: checks every row, then writes the type and the standard
     * value back into the row. Throws IllegalArgumentException on the first bad value,
     * so call it BEFORE anything is saved.
     */
    public static void prepare(List<DocumentSaveRequest.MetadataRequest> list) {
        if (list == null) return;
        for (DocumentSaveRequest.MetadataRequest m : list) {
            if (m == null || m.getKey() == null || m.getKey().isBlank()) continue;
            String type = cleanType(m.getDataType());
            m.setDataType(type);
            m.setValue(normalize(m.getKey().trim(), type, m.getValue()));
        }
    }
}
