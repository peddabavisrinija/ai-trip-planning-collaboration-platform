package com.tripwarroom.tripplanner.dto;

import java.util.List;

public record DatasetImportResponse(
        int totalRows,
        int importedRows,
        int skippedRows,
        List<RowError> errors
) {
    public record RowError(int rowNumber, String message) {}
}