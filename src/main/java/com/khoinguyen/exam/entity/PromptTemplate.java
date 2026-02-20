package com.khoinguyen.exam.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

@Entity
@Table(name = "prompt_templates",
        indexes = {
                @Index(name = "idx_template_active", columnList = "is_active")
        })
@Getter
@Setter
public class PromptTemplate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nameVi;

    @Column(nullable = false, length = 100)
    private String nameEn;

    @Column(columnDefinition = "TEXT")
    private String descriptionVi;

    @Column(columnDefinition = "TEXT")
    private String descriptionEn;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String templateText;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String outputFormat;

    @Column(length = 50)
    private String llmModel = "llama3.1:8b";

    @Column(name = "is_active")
    private boolean active = true;

    @Column(columnDefinition = "TIMESTAMPTZ")
    private OffsetDateTime createdAt = OffsetDateTime.now();

    @Column(name = "version")
    private String version;
}

