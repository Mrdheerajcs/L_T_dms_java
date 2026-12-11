package com.dmsBackend.response;

import java.time.LocalDateTime;
import java.util.List;

/** Small request / response shapes for Favorites and Classifications. */
public final class FavoriteDtos {

    private FavoriteDtos() {}

    /** body of POST / PUT /api/classifications */
    public record ClassificationRequest(String name, String color) {}

    /** body of PUT /api/classifications/record/{headerId} : the full set of labels this record should have */
    public record RecordLabelsRequest(List<Long> classificationIds) {}

    public record ClassificationDto(Long id, String name, String color, long recordCount) {}

    public record LabelDto(Long id, String name, String color) {}

    public record FavoriteItem(
            Integer headerId,
            String title,
            String fileNo,
            String subject,
            String category,
            String branch,
            String department,
            String approvalStatus,
            LocalDateTime favoritedOn,
            List<LabelDto> labels) {}
}
