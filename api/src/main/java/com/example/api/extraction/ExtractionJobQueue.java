package com.example.api.extraction;

/** Queue of documents waiting for extraction by the AI service. */
public interface ExtractionJobQueue {

    void enqueue(ExtractionJob job);

    /** Returns the next job, or {@code null} when the queue is empty. */
    ExtractionJob dequeue();
}
