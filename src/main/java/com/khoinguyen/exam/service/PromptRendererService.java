package com.khoinguyen.exam.service;

import com.khoinguyen.exam.dto.RenderPromptRequest;

public interface PromptRendererService {
    String renderPrompt(RenderPromptRequest request);
}
