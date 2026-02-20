package com.khoinguyen.exam.entity;

import com.khoinguyen.exam.entity.enumable.Difficulty;
import com.khoinguyen.exam.entity.enumable.QuestionType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "exam_questions",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_exam_question_order",
                        columnNames = {"exam_id", "question_number"})
        })
@Getter
@Setter
public class ExamQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "exam_id", nullable = false)
    private GeneratedExam exam;

    @Column(nullable = false)
    private Short questionNumber;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String questionText;

    @Enumerated(EnumType.STRING)
    @Column(length = 30, nullable = false)
    private QuestionType questionType;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private Difficulty difficulty;

    @Column(nullable = false)
    private String optionA;

    @Column(nullable = false)
    private String optionB;

    @Column(nullable = false)
    private String optionC;

    @Column(nullable = false)
    private String optionD;

    @Column(nullable = false, length = 1)
    private String correctAnswer;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String explanation;

    @Column(columnDefinition = "TEXT")
    private String explanationWrongA;

    @Column(columnDefinition = "TEXT")
    private String explanationWrongB;

    @Column(columnDefinition = "TEXT")
    private String explanationWrongC;

    @Column(columnDefinition = "TEXT")
    private String explanationWrongD;

    private Short sourcePageNumber;

    @Column(columnDefinition = "TEXT")
    private String sourceExcerpt;

    @Column(precision = 3, scale = 2)
    private BigDecimal marks = BigDecimal.ONE;

    @Column(columnDefinition = "TIMESTAMPTZ")
    private OffsetDateTime createdAt = OffsetDateTime.now();
}

