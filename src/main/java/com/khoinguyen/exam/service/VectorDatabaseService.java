package com.khoinguyen.exam.service;

import com.khoinguyen.exam.dto.ExamDraftRequest;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

public interface VectorDatabaseService {
    public UUID ingest(ExamDraftRequest request);
    public List<String> searchChunk(String queryText, UUID documentId);
}
