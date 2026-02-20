package com.khoinguyen.exam.utils;

import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

@Component
@RequiredArgsConstructor
public class MapperUtil {

    private final ModelMapper modelMapper;

    public <S, T> T map(S source, Class<T> targetClass) {
        return source == null ? null : modelMapper.map(source, targetClass);
    }

    public <S, T> List<T> mapList(
            Collection<S> sources,
            Class<T> targetClass
    ) {
        if (sources == null || sources.isEmpty()) {
            return Collections.emptyList();
        }

        return sources.stream()
                .map(source -> modelMapper.map(source, targetClass))
                .toList();
    }
}

