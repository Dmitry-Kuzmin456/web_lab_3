package minio;

import io.minio.MinioClient;
import io.minio.*;
import utils.SvgGenerator;
import models.Point;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import javax.transaction.xa.XAException;
import javax.transaction.xa.XAResource;
import javax.transaction.xa.Xid;

public class MinioXAResource implements XAResource {

    private final MinioClient minioClient;
    private final Point point;
    private final double r;
    private String tempObjectName;
    private String finalObjectName;
    private Xid currentXid;
    private boolean prepared = false;

    public MinioXAResource(MinioClient minioClient, Point point, double r) {
        this.minioClient = minioClient;
        this.point = point;
        this.r = r;
        this.tempObjectName = "point_" + point.getId() + "_temp.svg";
        this.finalObjectName = "point_" + point.getId() + ".svg";
    }

    @Override
    public void start(Xid xid, int flags) throws XAException {
        this.currentXid = xid;
        this.prepared = false;
        System.out.println("[MINIO XA] Start transaction: " + xid);
    }

    @Override
    public void end(Xid xid, int flags) throws XAException {
        System.out.println("[MINIO XA] End transaction: " + xid);
    }

    @Override
    public int prepare(Xid xid) throws XAException {
        try {
            System.out.println("[MINIO XA] Preparing transaction: " + xid);

            String svgContent = SvgGenerator.generateSvg(point, r);
            ensureBucketExists("points-graphs");

            minioClient.putObject(
                    PutObjectArgs.builder()
                            .bucket("points-graphs")
                            .object(tempObjectName)
                            .stream(new ByteArrayInputStream(svgContent.getBytes(StandardCharsets.UTF_8)),
                                    svgContent.getBytes(StandardCharsets.UTF_8).length, -1)
                            .contentType("image/svg+xml")
                            .build());

            this.prepared = true;
            System.out.println("[MINIO XA] Prepared successfully, temp object: " + tempObjectName);
            return XA_OK;

        } catch (Exception e) {
            System.err.println("[MINIO XA] Prepare failed: " + e.getMessage());
            throw new XAException(XAException.XAER_RMERR);
        }
    }

    @Override
    public void commit(Xid xid, boolean onePhase) throws XAException {
        try {
            System.out.println("[MINIO XA] Committing transaction: " + xid);

            if (!prepared && !onePhase) {
                throw new XAException(XAException.XAER_PROTO);
            }

            if (onePhase && !prepared) {
                prepare(xid);
            }

            minioClient.copyObject(
                    CopyObjectArgs.builder()
                            .bucket("points-graphs")
                            .object(finalObjectName)
                            .source(
                                    CopySource.builder()
                                            .bucket("points-graphs")
                                            .object(tempObjectName)
                                            .build())
                            .build());

            minioClient.removeObject(
                    RemoveObjectArgs.builder()
                            .bucket("points-graphs")
                            .object(tempObjectName)
                            .build());

            System.out.println("[MINIO XA] Committed successfully: " + finalObjectName);

        } catch (Exception e) {
            System.err.println("[MINIO XA] Commit failed: " + e.getMessage());
            throw new XAException(XAException.XAER_RMERR);
        } finally {
            this.prepared = false;
            this.currentXid = null;
        }
    }

    @Override
    public void rollback(Xid xid) throws XAException {
        try {
            System.out.println("[MINIO XA] Rolling back transaction: " + xid);

            if (tempObjectName != null) {
                minioClient.removeObject(
                        RemoveObjectArgs.builder()
                                .bucket("points-graphs")
                                .object(tempObjectName)
                                .build());
            }

            System.out.println("[MINIO XA] Rollback completed");

        } catch (Exception e) {
            System.err.println("[MINIO XA] Rollback failed: " + e.getMessage());
            throw new XAException(XAException.XAER_RMERR);
        } finally {
            this.prepared = false;
            this.currentXid = null;
        }
    }

    @Override
    public boolean isSameRM(XAResource xaResource) throws XAException {
        return xaResource instanceof MinioXAResource;
    }

    @Override
    public Xid[] recover(int flag) throws XAException {
        System.out.println("[MINIO XA] Recovery called with flag: " + flag);
        return new Xid[0];
    }

    @Override
    public int getTransactionTimeout() throws XAException {
        return 60;
    }

    @Override
    public boolean setTransactionTimeout(int seconds) throws XAException {
        return true;
    }

    @Override
    public void forget(Xid xid) throws XAException {
        System.out.println("[MINIO XA] Forget transaction: " + xid);
        this.currentXid = null;
        this.prepared = false;
    }

    private void ensureBucketExists(String bucketName) throws Exception {
        if (!minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucketName).build())) {
            minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucketName).build());
        }
    }
}