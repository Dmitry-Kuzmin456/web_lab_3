package managerBeans;

import jakarta.annotation.Resource;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import jakarta.transaction.TransactionSynchronizationRegistry;
import minio.MinioXAResource;
import models.Point;

import jakarta.transaction.TransactionManager;
import java.util.List;

@Stateless
public class DataBaseManager {

    @PersistenceContext(unitName = "myApp")
    private EntityManager entityManager;

    @Inject
    private AreaChecker areaChecker;

    @Inject
    private io.minio.MinioClient minioClient;

    @Resource
    private TransactionSynchronizationRegistry tsr;

    @Resource(lookup = "java:jboss/TransactionManager")
    private TransactionManager transactionManager;

    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public Point checkAndSavePoint(double x, double y, double r) {
        if (r <= 0) {
            throw new RuntimeException("R must be positive");
        }

        boolean status = areaChecker.isInTheSpot(x, y, r);
        Point newPoint = new Point(x, y, r, status);

        System.out.println("Starting distributed XA transaction");

        try {
            entityManager.persist(newPoint);
            entityManager.flush();
            System.out.println("[POSTGRESQL] Point saved with ID: " + newPoint.getId());

            MinioXAResource minioXAResource = new MinioXAResource(minioClient, newPoint, r);

            transactionManager.getTransaction().enlistResource(minioXAResource);

            System.out.println("[JTA XA TRANSACTION] MinioXAResource enlisted successfully");

        } catch (Exception e) {
            throw new RuntimeException("Failed distributed XA transaction: " + e.getMessage(), e);
        }

        System.out.println("[JTA XA TRANSACTION] Completed successfully ===");
        return newPoint;
    }

    @TransactionAttribute(TransactionAttributeType.SUPPORTS)
    public List<Point> getPoints() {
        TypedQuery<Point> query = entityManager.createQuery(
                "SELECT p FROM Point p ORDER BY p.id DESC", Point.class
        );
        return query.getResultList();
    }
}