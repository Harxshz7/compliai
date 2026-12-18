package com.example.api.document;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

import org.springframework.stereotype.Component;

import com.example.api.config.S3StorageProperties;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.ServerSideEncryption;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;

/** Small wrapper around the S3 SDK for object upload, existence checks and signed reads. */
@Component
public class DocumentStorage {

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final S3StorageProperties properties;
    private volatile boolean bucketReady;

    public DocumentStorage(S3Client s3Client, S3Presigner s3Presigner,
            S3StorageProperties properties) {
        this.s3Client = s3Client;
        this.s3Presigner = s3Presigner;
        this.properties = properties;
    }

    public String bucket() {
        return properties.bucket();
    }

    public long presignTtlSeconds() {
        return properties.presignTtl().toSeconds();
    }

    public boolean objectExists(String key) {
        try {
            ensureBucket();
            s3Client.headObject(HeadObjectRequest.builder()
                    .bucket(properties.bucket())
                    .key(key)
                    .build());
            return true;
        } catch (NoSuchKeyException ex) {
            return false;
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                return false;
            }
            throw new DocumentStorageException("Could not check the stored object", ex);
        }
    }

    /** Stores the object with server-side encryption (SSE-S3 / AES256). */
    public void putObject(String key, byte[] bytes, String contentType) {
        try {
            ensureBucket();
            PutObjectRequest request = PutObjectRequest.builder()
                    .bucket(properties.bucket())
                    .key(key)
                    .contentType(contentType)
                    .contentLength((long) bytes.length)
                    .serverSideEncryption(ServerSideEncryption.AES256)
                    .build();
            s3Client.putObject(request, RequestBody.fromBytes(bytes));
        } catch (S3Exception ex) {
            throw new DocumentStorageException("Could not store the document", ex);
        }
    }

    public record SignedUrl(String url, Instant expiresAt) {
    }

    public SignedUrl presignGet(String key, String filename, String contentType) {
        return presignGet(key, filename, contentType, false);
    }

    /** Signed read URL; {@code inline} renders in the browser instead of downloading. */
    public SignedUrl presignGet(String key, String filename, String contentType, boolean inline) {
        try {
            String safeName = URLEncoder.encode(filename, StandardCharsets.UTF_8)
                    .replace("+", "%20");
            String disposition = (inline ? "inline" : "attachment")
                    + "; filename=\"" + safeName + "\"";
            GetObjectRequest getRequest = GetObjectRequest.builder()
                    .bucket(properties.bucket())
                    .key(key)
                    .responseContentType(contentType)
                    .responseContentDisposition(disposition)
                    .build();
            GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                    .signatureDuration(properties.presignTtl())
                    .getObjectRequest(getRequest)
                    .build();
            PresignedGetObjectRequest presigned = s3Presigner.presignGetObject(presignRequest);
            return new SignedUrl(presigned.url().toString(), presigned.expiration());
        } catch (RuntimeException ex) {
            throw new DocumentStorageException("Could not create a download URL", ex);
        }
    }

    private void ensureBucket() {
        if (bucketReady) {
            return;
        }
        synchronized (this) {
            if (bucketReady) {
                return;
            }
            try {
                s3Client.headBucket(HeadBucketRequest.builder()
                        .bucket(properties.bucket())
                        .build());
            } catch (S3Exception ex) {
                if (ex.statusCode() != 404) {
                    throw new DocumentStorageException("Could not reach object storage", ex);
                }
                try {
                    s3Client.createBucket(CreateBucketRequest.builder()
                            .bucket(properties.bucket())
                            .build());
                } catch (S3Exception createEx) {
                    if (createEx.statusCode() != 409) {
                        throw new DocumentStorageException("Could not create the storage bucket", createEx);
                    }
                }
            }
            bucketReady = true;
        }
    }
}
