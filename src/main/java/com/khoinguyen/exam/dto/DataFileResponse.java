package com.khoinguyen.exam.dto;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Builder
public class DataFileResponse {
    private String link;
    private byte[] resource;
    ExamDraftResponse response;
}
