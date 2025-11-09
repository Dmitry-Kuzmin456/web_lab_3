package minio;

import javax.transaction.xa.XAException;
import javax.transaction.xa.XAResource;
import javax.transaction.xa.Xid;

public class MinioXAResource implements XAResource {

    private final MinioService minioService;
    private final String bucketName;
    private final String objectName;
    private final byte[] svgContent;
    private String tempObjectName;

    public MinioXAResource(MinioService minioService, String bucketName,
                           String objectName, byte[] svgContent) {
        this.minioService = minioService;
        this.bucketName = bucketName;
        this.objectName = objectName;
        this.svgContent = svgContent;
    }

    @Override
    public void start(Xid xid, int flags) throws XAException {

    }

    @Override
    public void end(Xid xid, int flags) throws XAException {

    }

    @Override
    public int prepare(Xid xid) throws XAException {
        try {
            this.tempObjectName = objectName + "_temp_" + System.currentTimeMillis();
            minioService.putObjectTemp(bucketName, tempObjectName, svgContent);
            System.out.println("=== [MINIO XA] Phase 1 PREPARED: Temporary object created: " + tempObjectName);
            return XA_OK;
        } catch (Exception e) {
            throw new XAException("Failed to prepare MinIO transaction: " + e.getMessage());
        }
    }

    @Override
    public void commit(Xid xid, boolean onePhase) throws XAException {
        try {
            if (tempObjectName != null) {
                minioService.commitObject(bucketName, tempObjectName, objectName);
                System.out.println("=== [MINIO XA] Phase 2 COMMITTED: Object saved: " + objectName);
            }
        } catch (Exception e) {
            throw new XAException("Failed to commit MinIO transaction: " + e.getMessage());
        }
    }

    @Override
    public void rollback(Xid xid) throws XAException {
        try {
            if (tempObjectName != null) {
                minioService.rollbackObject(bucketName, tempObjectName);
                System.out.println("=== [MINIO XA] ROLLED BACK: Temp object removed: " + tempObjectName);
            }
        } catch (Exception e) {
            throw new XAException("Failed to rollback MinIO transaction: " + e.getMessage());
        }
    }

    @Override
    public void forget(Xid xid) throws XAException {}

    @Override
    public boolean isSameRM(XAResource xaResource) throws XAException {
        return xaResource instanceof MinioXAResource;
    }

    @Override
    public Xid[] recover(int flag) throws XAException {
        return new Xid[0];
    }

    @Override
    public int getTransactionTimeout() throws XAException {
        return 0;
    }

    @Override
    public boolean setTransactionTimeout(int seconds) throws XAException {
        return true;
    }
}