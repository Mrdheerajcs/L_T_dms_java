package com.dmsBackend.response;

import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
public class PasteResult {

    private String mode;
    private int okCount;
    private int skippedCount;
    private int failedCount;
    private String summary;
    private List<Item> items = new ArrayList<>();

    @Getter
    @Setter
    public static class Item {
        private Integer headerId;
        private String title;
        private String status;        // OK | SKIPPED | FAILED
        private String message;
        private Integer newHeaderId;  // only for COPY

        public Item(Integer headerId, String title, String status, String message, Integer newHeaderId) {
            this.headerId = headerId;
            this.title = title;
            this.status = status;
            this.message = message;
            this.newHeaderId = newHeaderId;
        }
    }
}
