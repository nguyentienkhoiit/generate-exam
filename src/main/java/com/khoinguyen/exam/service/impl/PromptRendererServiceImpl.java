package com.khoinguyen.exam.service.impl;

import com.khoinguyen.exam.dto.RenderPromptRequest;
import com.khoinguyen.exam.entity.PromptTemplate;
import com.khoinguyen.exam.exception.BusinessException;
import com.khoinguyen.exam.repository.PromptTemplateRepository;
import com.khoinguyen.exam.service.PromptRendererService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;

import static com.khoinguyen.exam.utils.ParameterUtil.*;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
@RequiredArgsConstructor
public class PromptRendererServiceImpl implements PromptRendererService {
    private final PromptTemplateRepository promptTemplateRepository;

    @Value("${spring.ai.openai.chat.options.model}")
    private String llmModel;

    @Value("${spring.ai.openai.chat.options.version}")
    private String version;

    /**
     * Render prompt với đầy đủ tham số bao gồm topic
     */
    public String renderPrompt(RenderPromptRequest request) {
        PromptTemplate promptTemplate = promptTemplateRepository.findByLLMModelAndVersion(llmModel, version)
                .orElseThrow(() -> new BusinessException(
                        STR."Prompt template not found for LLM model: \{llmModel}",
                        NOT_FOUND)
                );
        String output = promptTemplate.getOutputFormat().replace("{item}",  String.valueOf(request.getTotalQuestions()));
        promptTemplate.setOutputFormat(output);

        // 1. Validation đầu vào
        validateInputs(
                request.getPdfContext(), request.getTotalQuestions(),
                request.getQuestionTypeDistribution(), request.getDifficultyDistribution()
        );

        // 2. Truncate context theo ngôn ngữ (detect tự động)
        String truncatedContext = truncateContextByLanguage(request.getPdfContext());

        // 3. Build human-readable strings
        String questionTypeHuman = buildDistributionString(
                request.getQuestionTypeDistribution(),
                Map.of(
                        "reading", "đọc hiểu", "grammar", "ngữ pháp",
                        "vocabulary", "từ vựng", "listening", "nghe"
                )
        );

        String difficultyHuman = buildDifficultyString(request.getDifficultyDistribution(), request.getTotalQuestions());

        String explanationLangHuman = "vi".equals(request.getExplanationLanguage())
                ? "TIẾNG VIỆT (ngắn gọn, tự nhiên cho học sinh Việt Nam)"
                : "ENGLISH (concise, academic style)";

        // 5. Render template AN TOÀN (thứ tự replace quan trọng: từ cụ thể → tổng quát)
        return promptTemplate.getTemplateText()
                .replace("{context}", escapeTemplatePlaceholders(truncatedContext))
                .replace("{total_questions}", String.valueOf(request.getTotalQuestions()))
                .replace("{question_type_distribution_human}", questionTypeHuman)
                .replace("{difficulty_distribution_human}", difficultyHuman)
                .replace("{explanation_language}", request.getExplanationLanguage())
                .replace("{explanation_language_human}", explanationLangHuman)
                .replace("{output_format}", promptTemplate.getOutputFormat());
    }

    /**
     * Escape các ký tự phá vỡ template: {, }, $, #, [
     * KHÔNG escape toàn bộ vì sẽ làm hỏng JSON schema trong template
     */
    private String escapeTemplatePlaceholders(String text) {
        if (text == null || text.isEmpty()) return "";
        return text
                .replace("{", "\\{")
                .replace("}", "\\}")
                .replace("$", "\\$")
                .replace("#", "\\#")
                .replace("[", "\\[")
                .replace("]", "\\]")
                .replace("%", "\\%"); // Tránh conflict với Spring Expression Language
    }

    /**
     * Detect ngôn ngữ và truncate context theo token limit chính xác
     */
    private String truncateContextByLanguage(String context) {
        if (context == null || context.isEmpty()) return "";

        // Detect ngôn ngữ đơn giản (có thể thay bằng thư viện chuyên dụng)
        boolean isVietnamese = context.chars()
                .filter(c -> c >= 0x00C0 && c <= 0x01BF) // Ký tự có dấu tiếng Việt
                .count() > context.length() * 0.05; // >5% ký tự có dấu → tiếng Việt

        double tokensPerWord = isVietnamese ? TOKENS_PER_WORD_VI : TOKENS_PER_WORD_EN;
        int maxWords = (int) (MAX_CONTEXT_TOKENS / tokensPerWord * 0.95); // Giữ 5% buffer

        String[] words = context.split("\\s+");
        if (words.length <= maxWords) return context;

        // Truncate + thêm marker an toàn (đã escape)
        String truncated = String.join(" ", Arrays.copyOfRange(words, 0, maxWords));
        return STR."\{truncated} [...] [NỘI DUNG ĐÃ ĐƯỢC RÚT GỌN DO GIỚI HẠN TOKEN]";
    }

    /**
     * Validation nghiêm ngặt trước khi render
     */
    private void validateInputs(
            String context,
            int totalQuestions,
            Map<String, Integer> questionTypeDist,
            Map<String, Integer> difficultyDist
    ) {

        if (context == null || context.trim().isEmpty()) {
            throw new BusinessException("Context must not be null or empty.", BAD_REQUEST);
        }

        if (totalQuestions <= 0 || totalQuestions > 100) {
            throw new BusinessException("Total number of questions must be between 1 and 100.", BAD_REQUEST);
        }

        if (questionTypeDist == null || questionTypeDist.isEmpty()) {
            throw new BusinessException("Question type distribution must not be null or empty.", BAD_REQUEST);
        }

        if (difficultyDist == null || difficultyDist.isEmpty()) {
            throw new BusinessException("Difficulty distribution must not be null or empty.", BAD_REQUEST);
        }

        int totalFromDistribution = questionTypeDist.values()
                .stream()
                .mapToInt(Integer::intValue)
                .sum();

        int totalFromLevelDistribution = difficultyDist.values()
                .stream()
                .mapToInt(Integer::intValue)
                .sum();

        if (totalFromDistribution != totalFromLevelDistribution) {
            throw new BusinessException(
                    STR."Total questions derived from distribution \{totalFromDistribution} does not match totalQuestions \{totalQuestions}.",
                    BAD_REQUEST
            );
        }
    }

    /**
     * Build human-readable string cho phân bố loại câu hỏi
     */
    private String buildDistributionString(Map<String, Integer> dist, Map<String, String> viNames) {
        return dist.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(e -> STR."\{e.getValue()} câu \{viNames.getOrDefault(e.getKey(), e.getKey())}")
                .collect(Collectors.joining(", "));
    }

    /**
     * Build human-readable string cho phân bố độ khó
     */
    private String buildDifficultyString(Map<String, Integer> dist, int total) {
        Map<String, String> viLabels = Map.of(
                "easy", "dễ",
                "medium", "trung bình",
                "hard", "khó"
        );

        return dist.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(e -> {
                    int count = e.getValue();
                    int percent = Math.round(count * 100f / total);
                    String label = viLabels.getOrDefault(e.getKey(), e.getKey());
                    return STR."\{count} câu \{label} (\{percent}%)";
                })
                .collect(Collectors.joining(", "));
    }
}
