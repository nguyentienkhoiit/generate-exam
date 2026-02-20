package com.khoinguyen.exam.external;

import com.khoinguyen.exam.dto.DataFileResponse;
import com.khoinguyen.exam.dto.ExamDraftRequest;
import com.khoinguyen.exam.dto.ExamDraftResponse;
import com.khoinguyen.exam.external.enumable.UserState;
import com.khoinguyen.exam.service.GenerationAiService;
import com.khoinguyen.exam.utils.PdfUtil;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.TelegramBotsApi;
import org.telegram.telegrambots.meta.api.methods.GetFile;
import org.telegram.telegrambots.meta.api.methods.send.SendDocument;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.*;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.updatesreceivers.DefaultBotSession;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.URL;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
@Service
public class TelegramBot extends TelegramLongPollingBot {
    private final GenerationAiService generationAiService;
    private final PdfUtil pdfUtil;

    // =========================
    // CONFIG
    // =========================
    private static final long MAX_PDF_SIZE = 50L * 1024 * 1024;
    private static final Duration TIMEOUT = Duration.ofMinutes(5);
    private static final int MAX_CONCURRENT_USERS = 5;

    @Value("${telegram.bot.username}")
    private String botUsername;

    @Value("${telegram.bot.token}")
    private String botToken;

    // =========================
    // STATE
    // =========================
    private final Map<String, UserState> userStates = new ConcurrentHashMap<>();
    private final Map<String, ExamDraftRequest> drafts = new ConcurrentHashMap<>();
    private final Map<String, Instant> lastActive = new ConcurrentHashMap<>();

    // =========================
    // SEMAPHORE & QUEUE
    // =========================
    private final Semaphore processingSemaphore = new Semaphore(MAX_CONCURRENT_USERS, true);
    private final Map<String, CompletableFuture<Void>> userProcessingFutures = new ConcurrentHashMap<>();
    private final Set<String> processingUsers = ConcurrentHashMap.newKeySet();
    private final Queue<String> waitingQueue = new ConcurrentLinkedQueue<>();
    private final Map<String, Long> queueJoinTime = new ConcurrentHashMap<>();
    private final AtomicInteger activeProcessingCount = new AtomicInteger(0);

    private final ScheduledExecutorService scheduler =
            Executors.newSingleThreadScheduledExecutor();
    private final ExecutorService processingExecutor =
            Executors.newFixedThreadPool(MAX_CONCURRENT_USERS);

    public TelegramBot(GenerationAiService generationAiService, PdfUtil pdfUtil) {
        this.generationAiService = generationAiService;
        this.pdfUtil = pdfUtil;
    }

    // =========================
    // INIT & CLEANUP
    // =========================
    @PostConstruct
    public void registerBot() throws TelegramApiException {
        TelegramBotsApi api = new TelegramBotsApi(DefaultBotSession.class);
        api.registerBot(this);
        startTimeoutWatcher();
        startQueueProcessor();
        log.info("✅ Telegram bot registered: {} with max {} concurrent users",
                botUsername, MAX_CONCURRENT_USERS);
    }

    @PreDestroy
    public void cleanup() {
        scheduler.shutdown();
        processingExecutor.shutdown();
        log.info("🧹 Cleaned up bot resources");
    }

    @Override
    public String getBotUsername() {
        return botUsername;
    }

    @Override
    public String getBotToken() {
        return botToken;
    }

    // =========================
    // ENTRY POINT
    // =========================
    @Override
    public void onUpdateReceived(Update update) {
        if (!update.hasMessage()) return;

        Message message = update.getMessage();
        String chatId = message.getChatId().toString();

        touch(chatId);
        userStates.putIfAbsent(chatId, UserState.WAITING_FOR_FILE);
        drafts.putIfAbsent(chatId, new ExamDraftRequest());

        // Kiểm tra user có đang trong quá trình xử lý không
        if (isUserProcessing(chatId)) {
            reply(chatId, "⏳ Bạn đang có đề thi đang được tạo. Vui lòng đợi kết quả trước khi tạo đề mới.");
            return;
        }

        if (message.hasDocument()) {
            handleDocument(message.getDocument(), chatId);
            return;
        }

        if (hasUnsupportedMedia(message)) {
            replyUnsupported(chatId);
            return;
        }

        if (message.hasText()) {
            handleText(message.getText().trim(), chatId);
        }
    }

    // =========================
    // SEMAPHORE MANAGEMENT
    // =========================
    private boolean tryAcquireProcessingSlot(String chatId) {
        if (processingSemaphore.tryAcquire()) {
            processingUsers.add(chatId);
            int active = activeProcessingCount.incrementAndGet();
            log.info("✅ User {} acquired processing slot. Active: {}/{}",
                    chatId, active, MAX_CONCURRENT_USERS);
            return true;
        }
        return false;
    }

    private void releaseProcessingSlot(String chatId) {
        processingSemaphore.release();
        processingUsers.remove(chatId);
        int active = activeProcessingCount.decrementAndGet();
        log.info("🔄 User {} released processing slot. Active: {}/{}",
                chatId, active, MAX_CONCURRENT_USERS);

        // Xử lý user tiếp theo trong queue
        processNextInQueue();
    }

    private boolean isUserProcessing(String chatId) {
        return processingUsers.contains(chatId) ||
                userProcessingFutures.containsKey(chatId);
    }

    private boolean isUserInQueue(String chatId) {
        return waitingQueue.contains(chatId);
    }

    private void addToQueue(String chatId) {
        if (!waitingQueue.contains(chatId)) {
            waitingQueue.add(chatId);
            queueJoinTime.put(chatId, System.currentTimeMillis());
            int position = getQueuePosition(chatId);
            reply(chatId, String.format(
                    "⏳ Hệ thống đang bận (%d/%d người dùng đang xử lý).\n" +
                            "Bạn đang ở vị trí #%d trong hàng đợi.\n" +
                            "Vui lòng đợi trong giây lát...",
                    activeProcessingCount.get(), MAX_CONCURRENT_USERS, position));
            log.info("User {} added to queue at position {}", chatId, position);
        }
    }

    private int getQueuePosition(String chatId) {
        int position = 1;
        for (String id : waitingQueue) {
            if (id.equals(chatId)) {
                return position;
            }
            position++;
        }
        return -1;
    }

    private void removeFromQueue(String chatId) {
        waitingQueue.remove(chatId);
        queueJoinTime.remove(chatId);
    }

    private void processNextInQueue() {
        String nextChatId = waitingQueue.poll();
        if (nextChatId != null) {
            queueJoinTime.remove(nextChatId);
            log.info("Processing next user in queue: {}", nextChatId);

            // Thông báo cho user
            reply(nextChatId,
                    "🎉 Đã đến lượt của bạn! Bắt đầu xử lý yêu cầu...");

            // Xử lý request đang pending
            UserState state = userStates.get(nextChatId);
            ExamDraftRequest draft = drafts.get(nextChatId);

            if (state == UserState.WAITING_FOR_TYPE_DISTRIBUTION && draft != null) {
                // Tự động trigger process
                processWithSemaphore(nextChatId, draft);
            }
        }
    }

    private void startQueueProcessor() {
        scheduler.scheduleAtFixedRate(() -> {
            // Thông báo vị trí trong queue mỗi 30 giây
            waitingQueue.forEach(chatId -> {
                Long joinTime = queueJoinTime.get(chatId);
                if (joinTime != null) {
                    long waitTime = (System.currentTimeMillis() - joinTime) / 1000;
                    int position = getQueuePosition(chatId);

                    if (waitTime > 30 && waitTime % 30 == 0) {
                        reply(chatId, String.format(
                                "⏳ Bạn đang ở vị trí #%d trong hàng đợi.\n" +
                                        "Thời gian chờ: %d giây", position, waitTime));
                    }
                }
            });
        }, 30, 30, TimeUnit.SECONDS);
    }

    // =========================
    // DOCUMENT HANDLING
    // =========================
    private void handleDocument(Document document, String chatId) {
        if (!"application/pdf".equals(document.getMimeType())) {
            replyUnsupported(chatId);
            return;
        }

        if (document.getFileSize() != null && document.getFileSize() > MAX_PDF_SIZE) {
            reply(chatId, "❌ File PDF vượt quá 50MB.");
            return;
        }

        try {
            String pdfText = extractPdfText(document);

            if (pdfText.isBlank()) {
                reply(chatId,
                        """
                        ❌ PDF không có text.
                        ⚠️ Có thể là PDF scan / hình ảnh.
                        """);
                return;
            }

            ExamDraftRequest draft = drafts.get(chatId);
            draft.setFileId(document.getFileId());
            draft.setFileName(document.getFileName());
            draft.setPdfText(pdfText);

            userStates.put(chatId, UserState.WAITING_FOR_TOPIC);
            reply(chatId, "📌 Nhập *topic* cho đề thi:");

        } catch (Exception e) {
            log.error("PDF extract error", e);
            reply(chatId, "❌ Không thể đọc nội dung PDF.");
        }
    }

    private String extractPdfText(Document document) throws Exception {
        File file = execute(new GetFile(document.getFileId()));
        String url = String.format(
                "https://api.telegram.org/file/bot%s/%s",
                getBotToken(), file.getFilePath());

        try (InputStream in = new URL(url).openStream();
             PDDocument pdf = PDDocument.load(in)) {

            if (pdf.isEncrypted()) {
                throw new IllegalStateException("Encrypted PDF");
            }

            PDFTextStripper stripper = new PDFTextStripper();
            return Optional.ofNullable(stripper.getText(pdf))
                    .map(String::trim)
                    .orElse("");
        }
    }

    private boolean hasUnsupportedMedia(Message m) {
        return m.hasPhoto() || m.hasVideo() || m.hasAudio()
                || m.hasVoice() || m.hasSticker();
    }

    private void replyUnsupported(String chatId) {
        reply(chatId,
                """
                ❌ Không hỗ trợ loại tài liệu này.
                📄 Chỉ nhận *PDF ≤ 50MB*
                """);
    }

    // =========================
    // TEXT FLOW
    // =========================
    private void handleText(String text, String chatId) {
        UserState state = userStates.get(chatId);
        ExamDraftRequest draft = drafts.get(chatId);

        try {
            switch (state) {
                case WAITING_FOR_FILE -> {
                    reply(chatId, "📄 Vui lòng upload *file PDF* để bắt đầu.");
                }

                case WAITING_FOR_TOPIC -> {
                    draft.setTopic(text);
                    userStates.put(chatId, UserState.WAITING_FOR_TOTAL_QUESTIONS);
                    reply(chatId, "🔢 Nhập *tổng số câu hỏi*:");
                }

                case WAITING_FOR_TOTAL_QUESTIONS -> {
                    int total = parseNonNegativeInt(text, chatId);
                    if (total <= 0) {
                        reply(chatId, "❌ Tổng số câu phải > 0");
                        return;
                    }

                    draft.setTotalQuestions(total);
                    userStates.put(chatId, UserState.WAITING_FOR_LEVEL_DISTRIBUTION);
                    reply(chatId,
                            """
                            📊 Nhập số câu theo *độ khó*
                            Format: easy,medium,hard
                            Ví dụ: 0,20,10
                            """);
                }

                case WAITING_FOR_LEVEL_DISTRIBUTION -> {
                    draft.setLevelDistribution(
                            parseDistribution(text,
                                    List.of("easy", "medium", "hard"),
                                    draft.getTotalQuestions(), chatId)
                    );

                    userStates.put(chatId, UserState.WAITING_FOR_TYPE_DISTRIBUTION);
                    reply(chatId,
                            """
                            🧩 Nhập số câu theo *dạng đề*
                            Format: reading,grammar,vocabulary,listening
                            Ví dụ: 15,0,10,5
                            """);
                }

                case WAITING_FOR_TYPE_DISTRIBUTION -> {
                    draft.setTypeDistribution(
                            parseDistribution(text,
                                    List.of("reading", "grammar", "vocabulary", "listening"),
                                    draft.getTotalQuestions(), chatId)
                    );

                    // Kiểm tra semaphore trước khi xử lý
                    if (tryAcquireProcessingSlot(chatId)) {
                        // Có slot trống, xử lý ngay
                        processWithSemaphore(chatId, draft);
                    } else {
                        // Không có slot, đưa vào queue
                        addToQueue(chatId);
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Invalid input from chatId={}: {}", chatId, e.getMessage());
        }
    }

    private void processWithSemaphore(String chatId, ExamDraftRequest draft) {
        CompletableFuture<Void> future = CompletableFuture.runAsync(() -> {
            try {
                processAndSend(chatId, draft);
            } finally {
                releaseProcessingSlot(chatId);
                userProcessingFutures.remove(chatId);
            }
        }, processingExecutor);

        userProcessingFutures.put(chatId, future);

        // Xử lý timeout
        future.orTimeout(5, TimeUnit.MINUTES)
                .exceptionally(throwable -> {
                    log.error("Processing timeout for user {}", chatId, throwable);
                    reply(chatId, "❌ Quá thời gian xử lý. Vui lòng thử lại.");
                    releaseProcessingSlot(chatId);
                    userProcessingFutures.remove(chatId);
                    cleanup(chatId);
                    return null;
                });
    }

    // =========================
    // VALIDATION
    // =========================
    private int parseNonNegativeInt(String text, String chatId) {
        try {
            int v = Integer.parseInt(text);
            if (v < 0) throw new NumberFormatException();
            return v;
        } catch (Exception e) {
            reply(chatId, "❌ Vui lòng nhập *số nguyên ≥ 0*");
            throw e;
        }
    }

    private Map<String, Integer> parseDistribution(
            String text,
            List<String> keys,
            int expected,
            String chatId) {
        String[] parts = text.split(",");
        if (parts.length != keys.size()) {
            reply(chatId, String.format("❌ Cần nhập đúng %d giá trị", keys.size()));
            throw new IllegalArgumentException();
        }

        Map<String, Integer> map = new LinkedHashMap<>();
        int sum = 0;

        for (int i = 0; i < keys.size(); i++) {
            int v = parseNonNegativeInt(parts[i].trim(), chatId);
            map.put(keys.get(i), v);
            sum += v;
        }

        if (sum != expected) {
            reply(chatId,
                    String.format("❌ Tổng = %d, nhưng cần = %d. Nhập lại!", sum, expected));
            throw new IllegalArgumentException();
        }

        return map;
    }

    // =========================
    // PROCESS & GENERATE PDF
    // =========================
    private void processAndSend(String chatId, ExamDraftRequest draft) {
        reply(chatId, "✅ Đã nhận đủ thông tin. Đang tạo đề thi 🚀");
        log.info("Processing exam for user {}: topic={}, totalQuestions={}",
                chatId, draft.getTopic(), draft.getTotalQuestions());

        try {
            // Gọi AI service để generate exam
            DataFileResponse response = generationAiService.generateExam(draft);

            if (response != null && response.getResponse() != null) {
                // Lấy ExamDraftResponse từ response
                ExamDraftResponse examResponse = response.getResponse();

                // Tạo filename với timestamp
                String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
                String fileName = String.format("Exam_%s_%s.pdf",
                        draft.getTopic().replaceAll("[^a-zA-Z0-9]", "_"), timestamp);

                // Generate PDF từ ExamDraftResponse
                log.info("Generating PDF for user {} with {} questions",
                        chatId, examResponse.getQuestions().size());

                byte[] pdfBytes = pdfUtil.generateExamPdf(examResponse, fileName);

                if (pdfBytes != null && pdfBytes.length > 0) {
                    // Gửi PDF
                    sendPdf(pdfBytes, chatId, fileName);
                    reply(chatId, String.format(
                            "✅ Tạo đề thi thành công!\n" +
                                    "📄 Tên file: %s\n" +
                                    "📊 Số câu hỏi: %d\n" +
                                    "⏱ Thời gian: %s",
                            fileName,
                            examResponse.getQuestions().size(),
                            timestamp.replace('_', ' ')));

                    log.info("Exam generated and PDF sent successfully for user {}", chatId);
                } else {
                    reply(chatId, "❌ Không thể tạo file PDF. Vui lòng thử lại.");
                }
            } else {
                reply(chatId, "❌ Không thể tạo đề thi. Vui lòng thử lại.");
            }
        } catch (Exception e) {
            log.error("Error generating exam for user {}", chatId, e);
            reply(chatId, "❌ Có lỗi xảy ra khi tạo đề thi: " + e.getMessage());
        } finally {
            cleanup(chatId);
        }
    }

    /**
     * Gửi file PDF lên Telegram
     * @param pdfBytes Nội dung file PDF
     * @param chatId ID chat của user
     * @param fileName Tên file hiển thị
     */
    public void sendPdf(byte[] pdfBytes, String chatId, String fileName) {
        try (InputStream is = new ByteArrayInputStream(pdfBytes)) {
            InputFile pdfFile = new InputFile(is, fileName);

            SendDocument sendDocument = new SendDocument();
            sendDocument.setChatId(chatId);
            sendDocument.setDocument(pdfFile);
            sendDocument.setCaption(String.format(
                    "📄 Exam Generated: %s\n" +
                            "✅ File đã sẵn sàng để tải xuống!",
                    fileName));

            execute(sendDocument);
            log.info("PDF sent successfully to user {}: {}", chatId, fileName);

        } catch (Exception e) {
            log.error("Failed to send PDF to Telegram for user {}", chatId, e);
            throw new IllegalStateException("Failed to send PDF to Telegram", e);
        }
    }

    // =========================
    // TIMEOUT
    // =========================
    private void startTimeoutWatcher() {
        scheduler.scheduleAtFixedRate(() -> {
            Instant now = Instant.now();
            lastActive.forEach((chatId, last) -> {
                if (Duration.between(last, now).compareTo(TIMEOUT) > 0) {
                    if (!isUserProcessing(chatId) && !isUserInQueue(chatId)) {
                        reply(chatId, "⏱ Quá thời gian. Phiên đã kết thúc.");
                        cleanup(chatId);
                    }
                }
            });
        }, 30, 30, TimeUnit.SECONDS);
    }

    private void touch(String chatId) {
        lastActive.put(chatId, Instant.now());
    }

    private void cleanup(String chatId) {
        userStates.remove(chatId);
        drafts.remove(chatId);
        lastActive.remove(chatId);
        removeFromQueue(chatId);
        userProcessingFutures.remove(chatId);
        processingUsers.remove(chatId);
        log.info("🧹 Cleaned up state for user {}", chatId);
    }

    // =========================
    // UTIL
    // =========================
    private void reply(String chatId, String text) {
        try {
            execute(new SendMessage(chatId, text));
        } catch (TelegramApiException e) {
            log.error("Reply error to chatId={}", chatId, e);
        }
    }
}