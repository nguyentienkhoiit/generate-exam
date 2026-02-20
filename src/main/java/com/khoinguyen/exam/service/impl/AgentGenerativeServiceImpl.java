package com.khoinguyen.exam.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.khoinguyen.exam.dto.ExamDraftResponse;
import com.khoinguyen.exam.service.AgentGenerativeService;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Service
public class AgentGenerativeServiceImpl implements AgentGenerativeService {

    private final ChatClient chatClient;

    public AgentGenerativeServiceImpl(
            @Qualifier("openAiChatModel") ChatModel chatModel
    ) {
        // BẮT BUỘC dùng builder() trong Spring AI mới
        this.chatClient = ChatClient.builder(chatModel).build();
    }

    @Override
    public ExamDraftResponse generate(String prompt) {
        return chatClient
                .prompt()
                .user(prompt)
                .call()
                .entity(ExamDraftResponse.class);
    }

//    @Override
//    public ExamDraftResponse generate(String prompt) {
//        // Gọi LLM và nhận response dạng String
//        String jsonResponse = chatClient.prompt()
//                .user(prompt)
//                .call()
//                .content(); // .content() trả về String
//
//        // Log raw JSON (dùng logger hoặc System.out)
//        System.out.println("=== RAW JSON FROM LLM ===");
//        System.out.println(jsonResponse);
//        System.out.println("==========================");
//
//        // Thử parse bằng ObjectMapper để xem lỗi chi tiết
//        ObjectMapper mapper = new ObjectMapper();
//        try {
//            ExamDraftResponse response = mapper.readValue(jsonResponse, ExamDraftResponse.class);
//            return response;
//        } catch (Exception e) {
//            e.printStackTrace();
//            // Ném exception hoặc xử lý tùy ý
//            throw new RuntimeException("Failed to parse LLM response: " + e.getMessage(), e);
//        }
//    }
}