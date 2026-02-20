package com.khoinguyen.exam.entity;

import com.khoinguyen.exam.entity.enumable.ExplanationLanguage;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

@Entity
@Table(name = "generated_exams",
        indexes = {
                @Index(name = "idx_exam_generation", columnList = "generation_id"),
                @Index(name = "idx_exam_created", columnList = "created_at DESC")
        })
@Getter
@Setter
public class GeneratedExam {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "generation_id", nullable = false, unique = true)
    private ExamGeneration generation;

    @Column(nullable = false, length = 255)
    private String title = "Đề trắc nghiệm tiếng Anh";

    @Column(nullable = false)
    private Short totalQuestions;

    private Short timeLimitMinutes = 45;

    @Column(columnDefinition = "JSONB")
    private String actualQuestionTypes;

    @Column(columnDefinition = "JSONB")
    private String actualDifficulties;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private ExplanationLanguage explanationLanguage = ExplanationLanguage.en;

    @Column(columnDefinition = "TIMESTAMPTZ")
    private OffsetDateTime createdAt = OffsetDateTime.now();
}

