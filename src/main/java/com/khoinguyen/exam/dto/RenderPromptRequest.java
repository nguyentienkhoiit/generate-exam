package com.khoinguyen.exam.dto;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

import java.util.Map;

@Setter
@Getter
@Builder
public class RenderPromptRequest {
    private String pdfContext;
    private int totalQuestions;
    private Map<String, Integer> questionTypeDistribution;
    private Map<String, Integer> difficultyDistribution;
    private String explanationLanguage;
}
