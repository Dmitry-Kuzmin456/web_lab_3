package managerBeans;

import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import models.Point;
import java.util.List;

@Stateless
public class DataBaseManager {

    @PersistenceContext(unitName = "myApp")
    private EntityManager entityManager;

    @Inject
    private AreaChecker areaChecker;


    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public Point checkAndSavePoint(double x, double y, double r) {
        if (r <= 0) {
            return null;
        }

        boolean status = areaChecker.isInTheSpot(x, y, r);
        Point newPoint = new Point(x, y, r, status);

        System.out.println("--- [EJB] Выполняем persist... ---");
        entityManager.persist(newPoint);

        System.out.println("--- [EJB] Выполняем flush... ---");
        entityManager.flush();
        System.out.println("--- [EJB] Flush выполнен. ---");

        return newPoint;
    }

    private void insertIntoTable(Point point) {
        entityManager.persist(point);
    }


    public List<Point> getPoints() {
        TypedQuery<Point> query = entityManager.createQuery("SELECT p FROM Point p ORDER BY p.id DESC", Point.class);
        return query.getResultList();
    }
}
