package com.example.api.extraction;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import com.example.api.config.ExtractionProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Redis list queue. Producers push to the left; the worker pops from the right,
 * so jobs are handled in FIFO order.
 */
@Component
public class RedisExtractionJobQueue implements ExtractionJobQueue {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final ExtractionProperties properties;

    public RedisExtractionJobQueue(StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            ExtractionProperties properties) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    @Override
    public void enqueue(ExtractionJob job) {
        try {
            String payload = objectMapper.writeValueAsString(job);
            redisTemplate.opsForList().leftPush(properties.queueKey(), payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialize the extraction job", ex);
        }
    }

    @Override
    public ExtractionJob dequeue() {
        String payload = redisTemplate.opsForList().rightPop(properties.queueKey());
        if (payload == null) {
            return null;
        }
        try {
            return objectMapper.readValue(payload, ExtractionJob.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not read the extraction job", ex);
        }
    }
}
