package com.khoinguyen.exam.utils;

import com.khoinguyen.exam.dto.ExamDraftResponse;
import com.lowagie.text.*;
import com.lowagie.text.Font;
import com.lowagie.text.pdf.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Component
@Slf4j
public class PdfUtil {

    // Font hỗ trợ tiếng Việt
    private static final String VIETNAMESE_FONT = "fonts/arial.ttf";
    private static Font TITLE_FONT;
    private static Font HEADER_FONT;
    private static Font NORMAL_FONT;
    private static Font BOLD_FONT;
    private static Font ITALIC_FONT;
    private static Font CORRECT_FONT;
    private static Font WRONG_FONT;

    // Colors
    private static final Color COLOR_BLUE = new Color(0, 102, 204);
    private static final Color COLOR_GREEN = new Color(0, 153, 0);
    private static final Color COLOR_RED = new Color(204, 0, 0);
    private static final Color COLOR_ORANGE = new Color(255, 128, 0);
    private static final Color COLOR_LIGHT_GRAY = new Color(230, 230, 230);
    private static final Color COLOR_DARK_GRAY = new Color(64, 64, 64);

    // Khởi tạo fonts hỗ trợ tiếng Việt
    static {
        try {
            BaseFont vietnameseBaseFont = BaseFont.createFont(
                    "fonts/arial.ttf",  // Đặt file arial.ttf trong resources/fonts/
                    BaseFont.IDENTITY_H,
                    BaseFont.EMBEDDED
            );

            TITLE_FONT = new Font(vietnameseBaseFont, 18, Font.BOLD, COLOR_BLUE);
            HEADER_FONT = new Font(vietnameseBaseFont, 14, Font.BOLD, COLOR_BLUE);
            NORMAL_FONT = new Font(vietnameseBaseFont, 11, Font.NORMAL, Color.BLACK);
            BOLD_FONT = new Font(vietnameseBaseFont, 11, Font.BOLD, Color.BLACK);
            ITALIC_FONT = new Font(vietnameseBaseFont, 10, Font.ITALIC, Color.GRAY);
            CORRECT_FONT = new Font(vietnameseBaseFont, 11, Font.BOLD, COLOR_GREEN);
            WRONG_FONT = new Font(vietnameseBaseFont, 10, Font.NORMAL, COLOR_RED);

        } catch (Exception e) {
            log.warn("Could not load Vietnamese font, using default fonts", e);
            // Fallback to default fonts
            TITLE_FONT = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, Font.BOLD, COLOR_BLUE);
            HEADER_FONT = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14, Font.BOLD, COLOR_BLUE);
            NORMAL_FONT = FontFactory.getFont(FontFactory.HELVETICA, 11, Font.NORMAL);
            BOLD_FONT = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, Font.BOLD);
            ITALIC_FONT = FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 10, Font.ITALIC);
            CORRECT_FONT = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, Font.BOLD, COLOR_GREEN);
            WRONG_FONT = FontFactory.getFont(FontFactory.HELVETICA, 10, Font.NORMAL, COLOR_RED);
        }
    }

    public byte[] generateExamPdf(ExamDraftResponse examResponse, String fileName) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();

        try {
            Document document = new Document(PageSize.A4);
            PdfWriter writer = PdfWriter.getInstance(document, baos);

            // Header/Footer event - FIXED: Không vẽ header ở trang đầu tiên
            writer.setPageEvent(new PdfPageEventHelper() {
                private boolean isFirstPage = true;

                @Override
                public void onStartPage(PdfWriter writer, Document document) {
                    // Không làm gì ở start page
                }

                @Override
                public void onEndPage(PdfWriter writer, Document document) {
                    try {
                        float headerWidth = document.right() - document.left();

                        // === HEADER - Chỉ vẽ từ trang thứ 2 trở đi ===
                        if (!isFirstPage) {
                            PdfPTable header = new PdfPTable(1);
                            header.setTotalWidth(headerWidth);

                            Font headerFont = new Font(NORMAL_FONT.getBaseFont(), 12, Font.BOLD, Color.WHITE);
                            PdfPCell cell = new PdfPCell(new Phrase("ĐỀ THI TIẾNG ANH", headerFont));
                            cell.setPadding(8);
                            cell.setBorder(Rectangle.NO_BORDER);
                            cell.setHorizontalAlignment(Element.ALIGN_CENTER);
                            cell.setBackgroundColor(COLOR_DARK_GRAY);
                            header.addCell(cell);

                            header.writeSelectedRows(0, -1, document.left(), document.top() + 20, writer.getDirectContent());
                        }
                        isFirstPage = false;

                        // === FOOTER - Vẽ ở tất cả các trang ===
                        PdfPTable footer = new PdfPTable(1);
                        footer.setTotalWidth(headerWidth);

                        String footerText = String.format("Trang %d | Tạo lúc: %s",
                                writer.getPageNumber(),
                                LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")));

                        Font footerFont = new Font(NORMAL_FONT.getBaseFont(), 9, Font.ITALIC, Color.GRAY);
                        PdfPCell footerCell = new PdfPCell(new Phrase(footerText, footerFont));
                        footerCell.setHorizontalAlignment(Element.ALIGN_CENTER);
                        footerCell.setBorder(Rectangle.TOP);
                        footerCell.setBorderColorTop(Color.LIGHT_GRAY);
                        footerCell.setPaddingTop(5);
                        footer.addCell(footerCell);

                        footer.writeSelectedRows(0, -1, document.left(), document.bottom() - 15, writer.getDirectContent());

                    } catch (Exception e) {
                        log.error("Error adding header/footer: {}", e.getMessage());
                    }
                }
            });

            document.open();

            // Add content - KHÔNG thêm tiêu đề ở đây nữa
            addExamInfo(document, examResponse);
            addQuestions(document, examResponse.getQuestions());
            addAnswerKey(document, examResponse.getQuestions());

            document.close();

            log.info("PDF generated successfully: {} pages, {} questions",
                    writer.getPageNumber(), examResponse.getQuestions().size());

        } catch (Exception e) {
            log.error("Error generating PDF", e);
            throw new RuntimeException("Failed to generate PDF", e);
        }

        return baos.toByteArray();
    }

    private void addExamInfo(Document document, ExamDraftResponse examResponse) throws DocumentException {
        // Tiêu đề chính - CHỈ XUẤT HIỆN 1 LẦN Ở TRANG ĐẦU
        Paragraph title = new Paragraph("ĐỀ THI TUYỂN DỤNG",
                new Font(TITLE_FONT.getBaseFont(), 20, Font.BOLD, COLOR_BLUE));
        title.setAlignment(Element.ALIGN_CENTER);
        title.setSpacingAfter(25);
        document.add(title);

        // Thông tin đề thi
        PdfPTable infoTable = new PdfPTable(2);
        infoTable.setWidthPercentage(70);
        infoTable.setSpacingAfter(25);
        infoTable.setHorizontalAlignment(Element.ALIGN_CENTER);

        addInfoRow(infoTable, "📌 Chủ đề:", "Không có");
        addInfoRow(infoTable, "📊 Tổng số câu:", String.valueOf(examResponse.getQuestions().size()));
        addInfoRow(infoTable, "⏱ Thời gian làm bài:", "60 phút");
        addInfoRow(infoTable, "🎯 Điểm tối đa:", "10.0");

        document.add(infoTable);

        // Đường kẻ ngang
        addHorizontalLine(document);
    }

    private void addQuestions(Document document, List<ExamDraftResponse.QuestionDraftResponse> questions) throws DocumentException {
        for (int i = 0; i < questions.size(); i++) {
            ExamDraftResponse.QuestionDraftResponse q = questions.get(i);

            // Thêm page break sau mỗi 10 câu
            if (i > 0 && i % 10 == 0) {
                document.newPage();
            }

            // Số thứ tự câu hỏi
            Font blueFont = new Font(BOLD_FONT.getBaseFont(), 12, Font.BOLD, COLOR_BLUE);
            Paragraph questionNumber = new Paragraph(String.format("Câu %d:", i + 1), blueFont);
            questionNumber.setSpacingBefore(15);
            questionNumber.setSpacingAfter(8);
            document.add(questionNumber);

            // Nội dung câu hỏi
            Paragraph questionText = new Paragraph(q.getQuestion_text(), NORMAL_FONT);
            questionText.setIndentationLeft(15);
            questionText.setSpacingAfter(10);
            document.add(questionText);

            // Thông tin metadata
            addQuestionMeta(document, q);

            // Đoạn văn nguồn (nếu có)
            if (q.getSource_excerpt() != null && !q.getSource_excerpt().isEmpty()
                    && !q.getSource_excerpt().contains("NO SOURCE TEXT")) {
                addSourceText(document, q.getSource_excerpt());
            }

            // Các lựa chọn
            addOptions(document, q);

            // Giải thích
            addExplanation(document, q);

            // Đường kẻ giữa các câu
            if (i < questions.size() - 1) {
                addDashedLine(document);
            }
        }
    }

    private void addAnswerKey(Document document, List<ExamDraftResponse.QuestionDraftResponse> questions) throws DocumentException {
        document.newPage();

        Paragraph answerTitle = new Paragraph("ĐÁP ÁN ĐỀ THI",
                new Font(HEADER_FONT.getBaseFont(), 18, Font.BOLD, COLOR_BLUE));
        answerTitle.setAlignment(Element.ALIGN_CENTER);
        answerTitle.setSpacingAfter(25);
        document.add(answerTitle);

        PdfPTable answerTable = new PdfPTable(4);
        answerTable.setWidthPercentage(80);
        answerTable.setHorizontalAlignment(Element.ALIGN_CENTER);
        answerTable.setSpacingAfter(20);

        // Header
        String[] headers = {"Câu", "Đáp án", "Dạng", "Độ khó"};
        Font headerFont = new Font(BOLD_FONT.getBaseFont(), 12, Font.BOLD, Color.WHITE);

        for (String header : headers) {
            PdfPCell headerCell = new PdfPCell(new Phrase(header, headerFont));
            headerCell.setBackgroundColor(COLOR_DARK_GRAY);
            headerCell.setHorizontalAlignment(Element.ALIGN_CENTER);
            headerCell.setPadding(8);
            answerTable.addCell(headerCell);
        }

        // Content
        for (int i = 0; i < questions.size(); i++) {
            ExamDraftResponse.QuestionDraftResponse q = questions.get(i);

            PdfPCell numberCell = new PdfPCell(new Phrase(String.valueOf(i + 1), NORMAL_FONT));
            numberCell.setHorizontalAlignment(Element.ALIGN_CENTER);
            numberCell.setPadding(6);
            answerTable.addCell(numberCell);

            Font answerFont = new Font(BOLD_FONT.getBaseFont(), 11, Font.BOLD, COLOR_GREEN);
            PdfPCell answerCell = new PdfPCell(new Phrase(q.getCorrect_answer(), answerFont));
            answerCell.setHorizontalAlignment(Element.ALIGN_CENTER);
            answerCell.setPadding(6);
            answerTable.addCell(answerCell);

            PdfPCell typeCell = new PdfPCell(new Phrase(getQuestionTypeText(q.getQuestion_type()), NORMAL_FONT));
            typeCell.setHorizontalAlignment(Element.ALIGN_CENTER);
            typeCell.setPadding(6);
            answerTable.addCell(typeCell);

            Font difficultyFont = getDifficultyColor(q.getDifficulty());
            PdfPCell difficultyCell = new PdfPCell(new Phrase(getDifficultyText(q.getDifficulty()), difficultyFont));
            difficultyCell.setHorizontalAlignment(Element.ALIGN_CENTER);
            difficultyCell.setPadding(6);
            answerTable.addCell(difficultyCell);
        }

        document.add(answerTable);
    }

    private void addQuestionMeta(Document document, ExamDraftResponse.QuestionDraftResponse q) throws DocumentException {
        PdfPTable metaTable = new PdfPTable(2);
        metaTable.setWidthPercentage(40);
        metaTable.setSpacingAfter(10);

        // Dạng câu hỏi
        PdfPCell typeLabelCell = new PdfPCell(new Phrase("📖 Dạng:", BOLD_FONT));
        typeLabelCell.setBorder(Rectangle.NO_BORDER);
        typeLabelCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
        typeLabelCell.setPadding(2);
        metaTable.addCell(typeLabelCell);

        PdfPCell typeValueCell = new PdfPCell(new Phrase(getQuestionTypeText(q.getQuestion_type()), NORMAL_FONT));
        typeValueCell.setBorder(Rectangle.NO_BORDER);
        typeValueCell.setHorizontalAlignment(Element.ALIGN_LEFT);
        typeValueCell.setPadding(2);
        metaTable.addCell(typeValueCell);

        // Độ khó
        PdfPCell difficultyLabelCell = new PdfPCell(new Phrase("⚡ Độ khó:", BOLD_FONT));
        difficultyLabelCell.setBorder(Rectangle.NO_BORDER);
        difficultyLabelCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
        difficultyLabelCell.setPadding(2);
        metaTable.addCell(difficultyLabelCell);

        Font difficultyFont = getDifficultyColor(q.getDifficulty());
        PdfPCell difficultyValueCell = new PdfPCell(new Phrase(getDifficultyText(q.getDifficulty()), difficultyFont));
        difficultyValueCell.setBorder(Rectangle.NO_BORDER);
        difficultyValueCell.setHorizontalAlignment(Element.ALIGN_LEFT);
        difficultyValueCell.setPadding(2);
        metaTable.addCell(difficultyValueCell);

        document.add(metaTable);
    }

    private void addSourceText(Document document, String sourceExcerpt) throws DocumentException {
        Paragraph sourceLabel = new Paragraph("📝 Đoạn văn:", BOLD_FONT);
        sourceLabel.setIndentationLeft(15);
        sourceLabel.setSpacingAfter(3);
        document.add(sourceLabel);

        Paragraph sourceText = new Paragraph(sourceExcerpt, ITALIC_FONT);
        sourceText.setIndentationLeft(25);
        sourceText.setSpacingAfter(10);
        document.add(sourceText);
    }

    private void addOptions(Document document, ExamDraftResponse.QuestionDraftResponse q) throws DocumentException {
        Paragraph optionsLabel = new Paragraph("Lựa chọn:", BOLD_FONT);
        optionsLabel.setIndentationLeft(15);
        optionsLabel.setSpacingAfter(5);
        document.add(optionsLabel);

        String[] optionLetters = {"A", "B", "C", "D"};
        String[] options = {q.getOption_a(), q.getOption_b(), q.getOption_c(), q.getOption_d()};

        for (int j = 0; j < optionLetters.length; j++) {
            Font optionFont = NORMAL_FONT;
            String prefix = String.format("  %s.", optionLetters[j]);

            if (q.getCorrect_answer() != null && q.getCorrect_answer().equalsIgnoreCase(optionLetters[j])) {
                optionFont = CORRECT_FONT;
                prefix = "  ✓ " + optionLetters[j] + ".";
            }

            Paragraph option = new Paragraph(prefix + " " + options[j], optionFont);
            option.setIndentationLeft(25);
            option.setSpacingAfter(3);
            document.add(option);
        }
    }

    private void addExplanation(Document document, ExamDraftResponse.QuestionDraftResponse q) throws DocumentException {
        if (q.getExplanation() != null && !q.getExplanation().isEmpty()) {
            document.add(new Paragraph("\n"));

            Paragraph explanationLabel = new Paragraph("📚 Giải thích:", BOLD_FONT);
            explanationLabel.setIndentationLeft(15);
            document.add(explanationLabel);

            Paragraph explanation = new Paragraph("  " + q.getExplanation(), ITALIC_FONT);
            explanation.setIndentationLeft(25);
            explanation.setSpacingAfter(8);
            document.add(explanation);

            // Giải thích đáp án sai
            String[] optionLetters = {"A", "B", "C", "D"};
            String[] wrongExplanations = {
                    q.getExplanation_wrong_a(),
                    q.getExplanation_wrong_b(),
                    q.getExplanation_wrong_c(),
                    q.getExplanation_wrong_d()
            };

            for (int j = 0; j < optionLetters.length; j++) {
                String wrongExp = wrongExplanations[j];
                if (wrongExp != null && !wrongExp.isEmpty()
                        && !wrongExp.contains("NOT wrong")
                        && !wrongExp.contains("not wrong")) {
                    Paragraph wrongOption = new Paragraph(
                            String.format("  ❌ Đáp án %s: %s", optionLetters[j], wrongExp),
                            WRONG_FONT);
                    wrongOption.setIndentationLeft(25);
                    wrongOption.setSpacingAfter(3);
                    document.add(wrongOption);
                }
            }
        }
    }

    private void addInfoRow(PdfPTable table, String label, String value) {
        PdfPCell labelCell = new PdfPCell(new Phrase(label, BOLD_FONT));
        labelCell.setBorder(Rectangle.NO_BORDER);
        labelCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
        labelCell.setPadding(5);
        table.addCell(labelCell);

        PdfPCell valueCell = new PdfPCell(new Phrase(value, NORMAL_FONT));
        valueCell.setBorder(Rectangle.NO_BORDER);
        valueCell.setHorizontalAlignment(Element.ALIGN_LEFT);
        valueCell.setPadding(5);
        table.addCell(valueCell);
    }

    private void addHorizontalLine(Document document) throws DocumentException {
        PdfPTable line = new PdfPTable(1);
        line.setWidthPercentage(90);

        PdfPCell cell = new PdfPCell(new Phrase(" "));
        cell.setBorder(Rectangle.BOTTOM);
        cell.setBorderWidthBottom(1);
        cell.setBorderColorBottom(Color.LIGHT_GRAY);
        cell.setPaddingBottom(5);
        line.addCell(cell);

        document.add(line);
    }

    private void addDashedLine(Document document) throws DocumentException {
        PdfPTable line = new PdfPTable(1);
        line.setWidthPercentage(90);

        PdfPCell cell = new PdfPCell(new Phrase(" "));
        cell.setBorder(Rectangle.BOTTOM);
        cell.setBorderWidthBottom(0.5f);
        cell.setBorderColorBottom(Color.LIGHT_GRAY);
        cell.setPaddingBottom(10);
        cell.setPaddingTop(15);
        line.addCell(cell);

        document.add(line);
    }

    private String getQuestionTypeText(String type) {
        if (type == null) return "Không xác định";

        return switch (type.toLowerCase()) {
            case "reading" -> "Đọc hiểu";
            case "grammar" -> "Ngữ pháp";
            case "vocabulary" -> "Từ vựng";
            case "listening" -> "Nghe";
            default -> type;
        };
    }

    private String getDifficultyText(String difficulty) {
        if (difficulty == null) return "Không xác định";

        return switch (difficulty.toLowerCase()) {
            case "easy" -> "Dễ";
            case "medium" -> "Trung bình";
            case "hard" -> "Khó";
            default -> difficulty;
        };
    }

    private Font getDifficultyColor(String difficulty) {
        if (difficulty == null) return NORMAL_FONT;

        try {
            return switch (difficulty.toLowerCase()) {
                case "easy" -> new Font(NORMAL_FONT.getBaseFont(), 11, Font.NORMAL, COLOR_GREEN);
                case "medium" -> new Font(NORMAL_FONT.getBaseFont(), 11, Font.NORMAL, COLOR_ORANGE);
                case "hard" -> new Font(NORMAL_FONT.getBaseFont(), 11, Font.NORMAL, COLOR_RED);
                default -> NORMAL_FONT;
            };
        } catch (Exception e) {
            return NORMAL_FONT;
        }
    }
}