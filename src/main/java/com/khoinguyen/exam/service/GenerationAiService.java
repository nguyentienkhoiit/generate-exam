package com.khoinguyen.exam.service;

import com.khoinguyen.exam.dto.DataFileResponse;
import com.khoinguyen.exam.dto.ExamDraftRequest;
import com.khoinguyen.exam.dto.PromptRequest;
import org.springframework.web.multipart.MultipartFile;

public interface GenerationAiService {

    DataFileResponse generateExam(ExamDraftRequest request);
}
