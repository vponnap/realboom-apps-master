package com.railcab.franchise.domain.location;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.railcab.franchise.domain.FranchiseException;

/**
 * Reads the locations import file: comma separated, a header line, quotes around a value that holds a comma, a quote ("" inside) or
 * a line break. The columns are {@code country_code,type,code,name,parent_type,parent_code,active,latitude,longitude,radius_m}; the
 * first four are required and the order is free (latitude, longitude and radius_m give the place's approximate centre, V22). Column names are matched ignoring case, spaces, "_" and "-". Blank lines are skipped.
 */
public final class LocationCsvParser {

    /** One data line as written: nothing is checked here beyond the file's shape. */
    public record Row(int number, int line, String countryCode, String type, String code, String name, String parentType, String parentCode,
                      String active, String latitude, String longitude, String radiusM) {

        /** A row without a centre (the columns of the first release). */
        public Row(int number, int line, String countryCode, String type, String code, String name, String parentType, String parentCode,
                   String active) {
            this(number, line, countryCode, type, code, name, parentType, parentCode, active, "", "", "");
        }
    }

    private static final Set<String> REQUIRED = Set.of("countrycode", "type", "code", "name");
    private static final Set<String> OPTIONAL = Set.of("parenttype", "parentcode", "active", "latitude", "longitude", "radiusm");

    private LocationCsvParser() {
    }

    /**
     * @throws FranchiseException (INVALID) when the text is too big, has no header, misses a required column, names an unknown column,
     *                            is badly quoted, or holds more than {@link LocationConstants#IMPORT_MAX_ROWS} data rows
     */
    public static List<Row> parse(String csv) {
        if (csv == null || csv.isBlank()) {
            throw FranchiseException.invalid("The CSV is empty");
        }
        if (csv.length() > LocationConstants.IMPORT_MAX_CSV_CHARS) {
            throw FranchiseException.invalid("The CSV is too big: at most " + LocationConstants.IMPORT_MAX_CSV_CHARS + " characters; split it into several imports");
        }
        List<Record> records = records(csv.startsWith("﻿") ? csv.substring(1) : csv);
        if (records.isEmpty()) {
            throw FranchiseException.invalid("The CSV has no header line");
        }
        Map<String, Integer> columns = header(records.get(0));
        List<Row> rows = new ArrayList<>();
        for (Record record : records.subList(1, records.size())) {
            if (rows.size() >= LocationConstants.IMPORT_MAX_ROWS) {
                throw FranchiseException.invalid("Too many rows: at most " + LocationConstants.IMPORT_MAX_ROWS + " per import; split the file");
            }
            rows.add(new Row(rows.size() + 1, record.line, value(record, columns, "countrycode"), value(record, columns, "type"),
                    value(record, columns, "code"), value(record, columns, "name"), value(record, columns, "parenttype"),
                    value(record, columns, "parentcode"), value(record, columns, "active"), value(record, columns, "latitude"),
                    value(record, columns, "longitude"), value(record, columns, "radiusm")));
        }
        return rows;
    }

    private record Record(int line, List<String> fields) {
    }

    private static Map<String, Integer> header(Record header) {
        Map<String, Integer> columns = new HashMap<>();
        for (int i = 0; i < header.fields.size(); i++) {
            String name = header.fields.get(i).toLowerCase(Locale.ROOT).replaceAll("[\\s_-]", "");
            if (!REQUIRED.contains(name) && !OPTIONAL.contains(name)) {
                throw FranchiseException.invalid("Unknown column '" + header.fields.get(i) + "'; the columns are country_code, type, code, name,"
                        + " parent_type, parent_code, active, latitude, longitude, radius_m");
            }
            if (columns.put(name, i) != null) {
                throw FranchiseException.invalid("Column '" + header.fields.get(i) + "' appears twice");
            }
        }
        for (String required : REQUIRED) {
            if (!columns.containsKey(required)) {
                throw FranchiseException.invalid("The CSV header is missing the column " + required);
            }
        }
        return columns;
    }

    private static String value(Record record, Map<String, Integer> columns, String column) {
        Integer index = columns.get(column);
        return index == null || index >= record.fields.size() ? "" : record.fields.get(index).trim();
    }

    private static List<Record> records(String text) {
        List<Record> records = new ArrayList<>();
        List<String> fields = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        boolean wasQuoted = false;
        int line = 1;
        int startLine = 1;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    if (c == '\n') {
                        line++;
                    }
                    field.append(c);
                }
            } else if (c == '"' && field.isEmpty() && !wasQuoted) {
                quoted = true;
                wasQuoted = true;
            } else if (c == ',') {
                fields.add(field.toString());
                field.setLength(0);
                wasQuoted = false;
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    i++;
                }
                end(records, fields, field, startLine);
                wasQuoted = false;
                line++;
                startLine = line;
            } else {
                field.append(c);
            }
        }
        if (quoted) {
            throw FranchiseException.invalid("A quoted value starting on line " + startLine + " is not closed");
        }
        end(records, fields, field, startLine);
        return records;
    }

    private static void end(List<Record> records, List<String> fields, StringBuilder field, int line) {
        fields.add(field.toString());
        field.setLength(0);
        boolean blank = fields.stream().allMatch(String::isBlank);
        if (!blank) {
            records.add(new Record(line, new ArrayList<>(fields)));
        }
        fields.clear();
    }
}
