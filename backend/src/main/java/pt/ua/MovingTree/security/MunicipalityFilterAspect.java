package pt.ua.MovingTree.security;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.hibernate.Session;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Enables the municipality Hibernate filter around repository calls made from
 * an authenticated HTTP request. Combined with the {@code @Filter}
 * declarations on the municipality-scoped entities, this makes municipality
 * isolation mandatory: a query cannot accidentally read another
 * municipality's rows when a caller is present.
 */
@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class MunicipalityFilterAspect {

    @PersistenceContext
    private EntityManager entityManager;

    private final CallerContext callerContext;

    public MunicipalityFilterAspect(CallerContext callerContext) {
        this.callerContext = callerContext;
    }

    @Around("execution(* org.springframework.data.repository.Repository+.*(..))"
            + " || execution(* pt.ua.MovingTree.repositories..*(..))")
    public Object applyMunicipalityFilter(ProceedingJoinPoint joinPoint) throws Throwable {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes)) {
            return joinPoint.proceed();
        }
        Long municipalityId = currentMunicipalityId();
        if (municipalityId == null || !TransactionSynchronizationManager.isActualTransactionActive()) {
            return joinPoint.proceed();
        }
        Session session;
        try {
            session = entityManager.unwrap(Session.class);
        } catch (RuntimeException ex) {
            return joinPoint.proceed();
        }
        if (session.getEnabledFilter(MunicipalityFilter.NAME) != null) {
            return joinPoint.proceed();
        }
        session.enableFilter(MunicipalityFilter.NAME)
                .setParameter(MunicipalityFilter.PARAMETER, municipalityId);
        try {
            return joinPoint.proceed();
        } finally {
            session.disableFilter(MunicipalityFilter.NAME);
        }
    }

    private Long currentMunicipalityId() {
        try {
            return callerContext.municipalityId();
        } catch (IllegalStateException ex) {
            return null;
        }
    }
}
