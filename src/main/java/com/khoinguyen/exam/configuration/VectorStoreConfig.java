package com.khoinguyen.exam.configuration;

import org.springframework.ai.transformer.splitter.TextSplitter;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class VectorStoreConfig {

    @Bean
    public TextSplitter textSplitter() {
        return new TokenTextSplitter(
                500,    // chunkSize – đủ ngữ cảnh
                80,     // minChunkSizeChars
                80,     // minChunkLengthToEmbed
                5000,   // maxNumChunks – không bị mất trang cuối
                true    // keepSeparator
        );
    }
}


