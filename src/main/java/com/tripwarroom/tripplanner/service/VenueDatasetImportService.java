package com.tripwarroom.tripplanner.service;

import com.tripwarroom.tripplanner.dto.DatasetImportResponse;
import com.tripwarroom.tripplanner.dto.VenueRequest;
import com.tripwarroom.tripplanner.entity.Venue;
import com.tripwarroom.tripplanner.repository.VenueRepository;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class VenueDatasetImportService {

    private static final int MAX_BYTES = 5 * 1024 * 1024;
    private static final int MAX_ROWS = 2000;

    private static final List<String> REQUIRED_HEADERS = List.of(
            "destination", "name", "category", "priceperperson",
            "hoursopen", "hoursclose", "rating", "popularityscore",
            "lat", "lng", "description", "dietarytags"
    );

    private final VenueService venueService;
    private final VenueRepository venueRepository;
    private final Validator validator;

    public VenueDatasetImportService(
            VenueService venueService,
            VenueRepository venueRepository,
            Validator validator) {
        this.venueService = venueService;
        this.venueRepository = venueRepository;
        this.validator = validator;
    }

    public DatasetImportResponse importCsv(byte[] bytes) {

        if (bytes == null || bytes.length == 0) {
            throw new IllegalArgumentException("The uploaded CSV file is empty");
        }
        if (bytes.length > MAX_BYTES) {
            throw new IllegalArgumentException("CSV file exceeds the 5 MB limit");
        }

        String csv = new String(bytes, StandardCharsets.UTF_8);
        if (!csv.isEmpty() && csv.charAt(0) == '\uFEFF') {
            csv = csv.substring(1);
        }

        List<List<String>> records = parseCsv(csv);
        if (records.isEmpty()) {
            throw new IllegalArgumentException("CSV file has no header row");
        }

        List<String> headers = records.get(0).stream()
                .map(value -> value.trim().toLowerCase(Locale.ROOT))
                .toList();

        if (!headers.equals(REQUIRED_HEADERS)) {
            throw new IllegalArgumentException(
                    "CSV headers must be exactly: " + String.join(",", REQUIRED_HEADERS));
        }

        int totalRows = 0;
        int importedRows = 0;
        int skippedRows = 0;
        List<DatasetImportResponse.RowError> errors = new ArrayList<>();
        Set<String> batchKeys = new HashSet<>();

        if (records.size() - 1 > MAX_ROWS) {
            throw new IllegalArgumentException("CSV exceeds the 2000 data-row limit");
        }

        for (int i = 1; i < records.size(); i++) {
            List<String> columns = records.get(i);
            int rowNumber = i + 1;

            if (columns.size() == 1 && columns.get(0).isBlank()) {
                continue;
            }

            totalRows++;

            try {
                if (columns.size() != REQUIRED_HEADERS.size()) {
                    throw new IllegalArgumentException(
                            "Expected 12 columns but found " + columns.size());
                }

                VenueRequest request = toRequest(columns);

                Set<ConstraintViolation<VenueRequest>> violations =
                        validator.validate(request);

                if (!violations.isEmpty()) {
                    String message = violations.stream()
                            .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                            .sorted()
                            .reduce((a, b) -> a + "; " + b)
                            .orElse("Validation failed");
                    throw new IllegalArgumentException(message);
                }

                String destinationKey = request.getDestination().trim()
                        .toLowerCase(Locale.ROOT);
                String nameKey = request.getName().trim()
                        .toLowerCase(Locale.ROOT);
                String key = destinationKey + "|" + nameKey;

                if (!batchKeys.add(key)) {
                    throw new IllegalArgumentException(
                            "Duplicate destination/name in this CSV file");
                }

                if (venueRepository.existsByDestinationIgnoreCaseAndNameIgnoreCase(
                        request.getDestination().trim(),
                        request.getName().trim())) {
                    throw new IllegalArgumentException(
                            "A venue with this destination and name already exists");
                }

                venueService.createVenue(request);
                importedRows++;

            } catch (Exception ex) {
                skippedRows++;
                String message = ex.getMessage() == null
                        ? "Invalid row"
                        : ex.getMessage();
                errors.add(new DatasetImportResponse.RowError(
                        rowNumber, message));
            }
        }

        return new DatasetImportResponse(
                totalRows, importedRows, skippedRows, List.copyOf(errors));
    }

    private VenueRequest toRequest(List<String> c) {
        VenueRequest r = new VenueRequest();
        r.setDestination(required(c.get(0), "destination"));
        r.setName(required(c.get(1), "name"));
        r.setCategory(required(c.get(2), "category"));
        r.setPricePerPerson(new BigDecimal(required(c.get(3), "pricePerPerson")));
        r.setHoursOpen(LocalTime.parse(required(c.get(4), "hoursOpen")));
        r.setHoursClose(LocalTime.parse(required(c.get(5), "hoursClose")));
        r.setRating(new BigDecimal(required(c.get(6), "rating")));
        r.setPopularityScore(Integer.valueOf(required(c.get(7), "popularityScore")));
        r.setLat(Double.valueOf(required(c.get(8), "lat")));
        r.setLng(Double.valueOf(required(c.get(9), "lng")));
        r.setDescription(c.get(10).trim());

        Set<String> tags = new HashSet<>();
        if (!c.get(11).isBlank()) {
            for (String tag : c.get(11).split("\\|")) {
                if (!tag.isBlank()) {
                    tags.add(tag.trim());
                }
            }
        }
        r.setDietaryTags(tags);
        return r;
    }

    private String required(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value.trim();
    }

    private List<List<String>> parseCsv(String input) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;

        for (int i = 0; i < input.length(); i++) {
            char ch = input.charAt(i);

            if (quoted) {
                if (ch == '"') {
                    if (i + 1 < input.length() && input.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    field.append(ch);
                }
            } else if (ch == '"' && field.length() == 0) {
                quoted = true;
            } else if (ch == ',') {
                row.add(field.toString());
                field.setLength(0);
            } else if (ch == '\n' || ch == '\r') {
                if (ch == '\r' && i + 1 < input.length()
                        && input.charAt(i + 1) == '\n') {
                    i++;
                }
                row.add(field.toString());
                field.setLength(0);
                if (!(row.size() == 1 && row.get(0).isBlank())) {
                    rows.add(row);
                }
                row = new ArrayList<>();
            } else {
                field.append(ch);
            }
        }

        if (quoted) {
            throw new IllegalArgumentException("CSV contains an unclosed quoted field");
        }

        if (field.length() > 0 || !row.isEmpty()) {
            row.add(field.toString());
            rows.add(row);
        }

        return rows;
    }
}