package com.amnex.uc34.equipment.document;

import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import java.io.InputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Object storage for documents (MinIO, S3 API). The only class that touches the MinIO SDK. */
@Component
public class DocumentStore {
    private final MinioClient client;
    private final String bucket;
    private volatile boolean bucketReady;

    public DocumentStore(@Value("${uc34.documents.endpoint:http://minio:9000}") String endpoint,
                         @Value("${uc34.documents.access-key:}") String accessKey,
                         @Value("${uc34.documents.secret-key:}") String secretKey,
                         @Value("${uc34.documents.bucket:documents}") String bucket) {
        this.client = MinioClient.builder().endpoint(endpoint).credentials(accessKey, secretKey).build();
        this.bucket = bucket;
    }

    public void put(String key, InputStream in, long size, String contentType) {
        try {
            ensureBucket();
            client.putObject(PutObjectArgs.builder().bucket(bucket).object(key).stream(in, size, -1)
                    .contentType(contentType).build());
        } catch (Exception e) {
            throw new IllegalStateException("document storage is unavailable", e);
        }
    }

    public byte[] get(String key) {
        try (InputStream in = client.getObject(GetObjectArgs.builder().bucket(bucket).object(key).build())) {
            return in.readAllBytes();
        } catch (Exception e) {
            throw new IllegalStateException("document storage is unavailable", e);
        }
    }

    public void remove(String key) {
        try {
            client.removeObject(RemoveObjectArgs.builder().bucket(bucket).object(key).build());
        } catch (Exception e) {
            throw new IllegalStateException("document storage is unavailable", e);
        }
    }

    private void ensureBucket() throws Exception {
        if (!bucketReady) {
            if (!client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
                client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            }
            bucketReady = true;
        }
    }
}
