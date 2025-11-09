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
import minio.MinioService;
import models.Point;
import utils.SvgGenerator;

import java.nio.charset.StandardCharsets;
import java.util.List;

@Stateless
public class DataBaseManager {

    @PersistenceContext(unitName = "myApp")
    private EntityManager entityManager;

    @Inject
    private AreaChecker areaChecker;

    @Inject
    private MinioService minioService;

    @Resource
    private TransactionSynchronizationRegistry tsr;

    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public Point checkAndSavePoint(double x, double y, double r) {
        if (r <= 0) {
            throw new RuntimeException("R must be positive");
        }

        boolean status = areaChecker.isInTheSpot(x, y, r);
        Point newPoint = new Point(x, y, r, status);

        System.out.println("Starting transaction");

        try {
            entityManager.persist(newPoint);
            entityManager.flush();
            System.out.println("[POSTGRESQL] Point saved with ID: " + newPoint.getId());

            String svgContent = SvgGenerator.generateSvg(newPoint, r);
            String objectName = "point_" + newPoint.getId() + ".svg";

            tsr.registerInterposedSynchronization(new jakarta.transaction.Synchronization() {
                @Override
                public void beforeCompletion() {
                    try {
                        minioService.putObjectTemp("points-graphs", objectName + "_temp", svgContent.getBytes(StandardCharsets.UTF_8));
                        System.out.println("[MINIO] Temp object created for transaction");
                    } catch (Exception e) {
                        throw new RuntimeException("Failed to prepare MinIO object: " + e.getMessage(), e);
                    }
                }

                @Override
                public void afterCompletion(int status) {
                    try {
                        if (status == jakarta.transaction.Status.STATUS_COMMITTED) {
                            minioService.commitObject("points-graphs", objectName + "_temp", objectName);
                            System.out.println("[MINIO] Object committed: " + objectName);
                        } else {
                            minioService.rollbackObject("points-graphs", objectName + "_temp");
                            System.out.println("[MINIO] Temp object rolled back: " + objectName + "_temp");
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            });

        } catch (Exception e) {
            throw new RuntimeException("Failed distributed transaction: " + e.getMessage(), e);
        }

        System.out.println("=== [JTA TRANSACTION] Completed successfully ===");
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
