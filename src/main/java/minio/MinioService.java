package minio;

import io.minio.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.io.ByteArrayInputStream;

@ApplicationScoped
public class MinioService {

    @Inject
    MinioClient minioClient;

    public void putObjectTemp(String bucketName, String objectName, byte[] content) throws Exception {
        ensureBucketExists(bucketName);

        minioClient.putObject(
                PutObjectArgs.builder()
                        .bucket(bucketName)
                        .object(objectName)
                        .stream(new ByteArrayInputStream(content), content.length, -1)
                        .contentType("image/svg+xml")
                        .build()
        );
    }

    public void commitObject(String bucketName, String tempObjectName, String finalObjectName) throws Exception {
        // Копируем объект с помощью copyObject
        minioClient.copyObject(
                CopyObjectArgs.builder()
                        .bucket(bucketName)
                        .object(finalObjectName)
                        .source(
                                CopySource.builder()
                                        .bucket(bucketName)
                                        .object(tempObjectName)
                                        .build()
                        )
                        .build()
        );

        removeObject(bucketName, tempObjectName);
    }

    public void rollbackObject(String bucketName, String tempObjectName) throws Exception {
        removeObject(bucketName, tempObjectName);
    }

    private void removeObject(String bucketName, String objectName) throws Exception {
        minioClient.removeObject(
                RemoveObjectArgs.builder()
                        .bucket(bucketName)
                        .object(objectName)
                        .build()
        );
    }

    private void ensureBucketExists(String bucketName) throws Exception {
        if (!minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucketName).build())) {
            minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucketName).build());
        }
    }
}