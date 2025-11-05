package beans;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Named;
import java.util.Date;

@Named("timeBean")
@RequestScoped
public class TimeBean {

    public Date getNow() {
        return new Date();
    }
}
