package com.ordersaga.inventoryservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ordersaga.inventoryservice.domain.IdempotencyKey;
import com.ordersaga.inventoryservice.exception.IdempotencyConflictException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Optional;
import java.util.function.Supplier;

@Service
public class IdempotencyService {

    private final IdempotencyTxHelper helper;
    private final ObjectMapper objectMapper;

    public IdempotencyService(IdempotencyTxHelper helper, ObjectMapper objectMapper) {
        this.helper = helper;
        this.objectMapper = objectMapper;
    }

    public <T> T execute(String idempotencyKey, Object payload, Class<T> responseType, Supplier<T> action) {
        String requestHash = hash(payload);

        Optional<IdempotencyKey> existing = helper.readExisting(idempotencyKey);
        if (existing.isPresent()) {
            return resolve(existing.get(), requestHash, responseType);
        }

        try {
            return helper.doExecute(idempotencyKey, requestHash, action);
        } catch (DataIntegrityViolationException e) {
            IdempotencyKey winner = helper.readExisting(idempotencyKey)
                    .orElseThrow(() -> new IllegalStateException(
                            "Idempotency key vanished after conflict: " + idempotencyKey, e));
            return resolve(winner, requestHash, responseType);
        }
    }

    private <T> T resolve(IdempotencyKey existing, String requestHash, Class<T> responseType) {
        if (!existing.getRequestHash().equals(requestHash)) {
            throw new IdempotencyConflictException(existing.getIdempotencyKey());
        }
        try {
            return objectMapper.readValue(existing.getResponseBody(), responseType);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to deserialize stored response", e);
        }
    }

    String hash(Object payload) {
        try {
            byte[] json = objectMapper.writeValueAsBytes(payload);
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(json);
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (JsonProcessingException | NoSuchAlgorithmException e) {
            throw new IllegalStateException("Failed to compute request hash", e);
        }
    }
}