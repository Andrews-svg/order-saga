package com.ordersaga.inventoryservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ordersaga.inventoryservice.domain.IdempotencyKey;
import com.ordersaga.inventoryservice.repository.IdempotencyKeyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.function.Supplier;

@Service
public class IdempotencyTxHelper {

    private final IdempotencyKeyRepository repository;
    private final ObjectMapper objectMapper;

    public IdempotencyTxHelper(IdempotencyKeyRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public Optional<IdempotencyKey> readExisting(String key) {
        return repository.findById(key);
    }

    @Transactional
    public <T> T doExecute(String key, String requestHash, Supplier<T> action) {
        T result = action.get();
        IdempotencyKey entity = new IdempotencyKey();
        entity.setIdempotencyKey(key);
        entity.setRequestHash(requestHash);
        try {
            entity.setResponseBody(objectMapper.writeValueAsString(result));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize response", e);
        }
        entity.setResponseStatus(200);
        repository.save(entity);
        return result;
    }
}