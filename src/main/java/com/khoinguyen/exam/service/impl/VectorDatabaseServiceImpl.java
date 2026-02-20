package com.khoinguyen.exam.service.impl;

import com.khoinguyen.exam.dto.ExamDraftRequest;
import com.khoinguyen.exam.service.VectorDatabaseService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TextSplitter;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
@Slf4j
public class VectorDatabaseServiceImpl implements VectorDatabaseService {
    private final VectorStore vectorStore;
    private final TextSplitter textSplitter;

    public VectorDatabaseServiceImpl(
            @Qualifier("ollamaVectorStore") VectorStore vectorStore,
            TextSplitter textSplitter
    ) {
        this.vectorStore = vectorStore;
        this.textSplitter = textSplitter;
    }

    @Override
    public UUID ingest(ExamDraftRequest request) {

        UUID documentId = UUID.randomUUID();

        Document document = new Document(
                request.getPdfText(),
                Map.of(
                        "documentId", documentId.toString(),
                        "fileName", Objects.requireNonNull(request.getFileName()),
                        "type", "PDF"
                )
        );

        List<Document> chunks = textSplitter.split(List.of(document));

        vectorStore.add(chunks);

        return documentId;
    }

    @Override
    public List<String> searchChunk(String queryText, UUID documentId) {

        SearchRequest request = SearchRequest.builder()
                .query(queryText)
                .topK(20)
                .similarityThreshold(0.0)
                .filterExpression(STR."documentId == '\{documentId.toString()}'")
                .build();

        var results = vectorStore.similaritySearch(request);

        log.info("Found {} chunks", results.size());

        results.forEach(d ->
                {
                    assert d.getText() != null;
                    log.info("metadata={}, score=?, text={}",
                            d.getMetadata(),
                            d.getText().substring(0, Math.min(100, d.getText().length())));
                }
        );

        return results.stream()
                .map(Document::getText)
                .toList();
    }

}
