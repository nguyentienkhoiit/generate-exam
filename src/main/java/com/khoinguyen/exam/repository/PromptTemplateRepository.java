package com.khoinguyen.exam.repository;

import com.khoinguyen.exam.entity.PromptTemplate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface PromptTemplateRepository extends JpaRepository<PromptTemplate, Long> {

    @Query("select p from PromptTemplate p where p.llmModel = ?1 and p.version = ?2 and p.active = true")
    Optional<PromptTemplate> findByLLMModelAndVersion(String model, String version);
}
