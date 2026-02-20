package com.khoinguyen.exam.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class PendingUpload {
    private String chatId;
    private String fileId;
    private String fileName;

    public PendingUpload(String fileId, String fileName) {
        this.fileId = fileId;
        this.fileName = fileName;
    }
}
