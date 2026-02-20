package com.khoinguyen.exam.entity;

import com.khoinguyen.exam.entity.enumable.LogType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

@Entity
@Table(name = "generation_logs",
        indexes = {
                @Index(name = "idx_log_generation", columnList = "generation_id, created_at"),
                @Index(name = "idx_log_type", columnList = "log_type, created_at")
        })
@Getter
@Setter
public class GenerationLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "generation_id", nullable = false)
    private ExamGeneration generation;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, nullable = false)
    private LogType logType;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String logContent;

    @Column(columnDefinition = "TIMESTAMPTZ")
    private OffsetDateTime createdAt = OffsetDateTime.now();
}

