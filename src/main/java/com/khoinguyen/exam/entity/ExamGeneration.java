package com.khoinguyen.exam.entity;

import com.khoinguyen.exam.entity.enumable.ExplanationLanguage;
import com.khoinguyen.exam.entity.enumable.GenerationStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

@Entity
@Table(name = "exam_generations",
        indexes = {
                @Index(name = "idx_generation_pdf", columnList = "pdf_id"),
                @Index(name = "idx_generation_status", columnList = "status, generated_at"),
                @Index(name = "idx_generation_pending", columnList = "status")
        })
@Getter
@Setter
public class ExamGeneration {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pdf_id", nullable = false)
    private PdfDocument pdf;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "template_id", nullable = false)
    private PromptTemplate template;

    @Column(nullable = false)
    private Short totalQuestions;

    @Column(nullable = false, columnDefinition = "JSONB")
    private String questionTypeDistribution;

    @Column(nullable = false, columnDefinition = "JSONB")
    private String difficultyDistribution;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private ExplanationLanguage explanationLanguage = ExplanationLanguage.vi;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String renderedPrompt;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String llmResponse;

    @Column(nullable = false, length = 50)
    private String llmModel;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private GenerationStatus status;

    @Column(columnDefinition = "TEXT")
    private String errorMessage;

    private Integer durationMs;

    @Column(columnDefinition = "TIMESTAMPTZ")
    private OffsetDateTime generatedAt = OffsetDateTime.now();
}

