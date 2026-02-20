package com.khoinguyen.exam.entity;

import com.khoinguyen.exam.entity.enumable.PdfLanguage;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

@Entity
@Table(name = "pdf_documents",
        indexes = {
                @Index(name = "idx_pdf_uploaded", columnList = "uploaded_at DESC"),
                @Index(name = "idx_pdf_processed", columnList = "processed_at")
        })
@Getter
@Setter
public class PdfDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 255)
    private String filename;

    @Column(nullable = false, length = 512)
    private String filePath;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String extractedText;

    @Column(nullable = false)
    private Short pageCount;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private PdfLanguage language = PdfLanguage.en;

    @Column(columnDefinition = "TIMESTAMPTZ")
    private OffsetDateTime uploadedAt = OffsetDateTime.now();

    @Column(columnDefinition = "TIMESTAMPTZ")
    private OffsetDateTime processedAt;
}
