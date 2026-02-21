package com.khoinguyen.exam.service.impl;

import com.khoinguyen.exam.dto.DataFileResponse;
import com.khoinguyen.exam.dto.ExamDraftRequest;
import com.khoinguyen.exam.dto.ExamDraftResponse;
import com.khoinguyen.exam.dto.RenderPromptRequest;
import com.khoinguyen.exam.service.AgentGenerativeService;
import com.khoinguyen.exam.service.GenerationAiService;
import com.khoinguyen.exam.service.PromptRendererService;
import com.khoinguyen.exam.service.VectorDatabaseService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class GenerationAiServiceImpl implements GenerationAiService {
    private final PromptRendererService promptRendererService;
    private final VectorDatabaseService vectorDatabaseService;
    private final AgentGenerativeService agentGenerativeService;

    @Override
    public DataFileResponse generateExam(ExamDraftRequest request) {
        UUID documentId = vectorDatabaseService.ingest(request);

        List<String> chucks = vectorDatabaseService.searchChunk(request.getTopic(), documentId);

        RenderPromptRequest renderPromptRequest = RenderPromptRequest.builder()
                .pdfContext(String.join(", ", chucks))
                .questionTypeDistribution(request.getTypeDistribution())
                .explanationLanguage("en")
                .difficultyDistribution(request.getLevelDistribution())
                .totalQuestions(request.getTotalQuestions())
                .build();

        String prompt = promptRendererService.renderPrompt(renderPromptRequest);
        ExamDraftResponse examDraftResponse = agentGenerativeService.generate(prompt);

        return DataFileResponse.builder()
                .response(examDraftResponse)
                .build();
    }
}
