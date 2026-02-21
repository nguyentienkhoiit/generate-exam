package com.khoinguyen.exam.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.khoinguyen.exam.dto.DataFileResponse;
import com.khoinguyen.exam.dto.ExamDraftRequest;
import com.khoinguyen.exam.dto.ResponseData;
import com.khoinguyen.exam.service.GenerationAiService;
import lombok.RequiredArgsConstructor;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;

import static org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/exam")
public class GenerationAiController {
    private final GenerationAiService generationAiService;

    @PostMapping(value = "/prompt-file", consumes = MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ResponseData<DataFileResponse>> generateExam(
            @RequestPart("file") MultipartFile file,
            @RequestPart("prompt") String promptString
    ) {
        try {
            // Parse JSON string thành object
            ObjectMapper objectMapper = new ObjectMapper();
            ExamDraftRequest request = objectMapper.readValue(promptString, ExamDraftRequest.class);

            // Extract text from PDF
            String pdfText = extractPdfText(file);

            // Set filename and pdf content
            request.setPdfText(pdfText);
            request.setFileName(file.getOriginalFilename());

            ResponseData<DataFileResponse> response = ResponseData.<DataFileResponse>builder()
                    .status(HttpStatus.CREATED.value())
                    .message("Create user successfully")
                    .data(generationAiService.generateExam(request))
                    .build();

            return ResponseEntity.status(HttpStatus.CREATED).body(response);

        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(ResponseData.<DataFileResponse>builder()
                            .status(HttpStatus.INTERNAL_SERVER_ERROR.value())
                            .message(STR."Error processing PDF file: \{e.getMessage()}")
                            .build());
        }
    }

    // Helper method to extract PDF text
    private String extractPdfText(MultipartFile file) throws IOException {
        try (InputStream inputStream = file.getInputStream()) {
            PDDocument document = PDDocument.load(inputStream);
            PDFTextStripper pdfStripper = new PDFTextStripper();
            String text = pdfStripper.getText(document);
            document.close();
            return text;
        }
    }

}
