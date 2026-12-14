package pt.ua.MovingTree.security;

import jakarta.persistence.EntityManager;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.hibernate.Filter;
import org.hibernate.Session;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.DefaultTransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import pt.ua.MovingTree.exceptions.MunicipalityFilterException;

/**
 * Enables the municipality Hibernate filter around repository calls made from
 * an authenticated HTTP request. Combined with the {@code @Filter}
 * declarations on the municipality-scoped entities, this makes municipality
 * isolation mandatory: a query cannot accidentally read another
 * municipality's rows when a caller is present.
 *
 * <p>The filter stays enabled for the whole transaction, so lazy loading and
 * any later ORM query in the same unit of work are also constrained. A
 * repository call made without an active transaction runs in a transaction
 * started here, so the filter is still applied. If the filter cannot be
 * applied, the call fails instead of running unscoped.
 */
@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class MunicipalityFilterAspect {
    private static final Object FILTER_SYNCHRONIZATION_KEY = new Object();

    private final EntityManager entityManager;
    private final CallerContext callerContext;
    private final PlatformTransactionManager transactionManager;

    public MunicipalityFilterAspect(
            EntityManager entityManager,
            CallerContext callerContext,
            PlatformTransactionManager transactionManager) {
        this.entityManager = entityManager;
        this.callerContext = callerContext;
        this.transactionManager = transactionManager;
    }

    @Around("execution(* org.springframework.data.repository.Repository+.*(..))"
            + " || execution(* pt.ua.MovingTree.repositories..*(..))")
    public Object applyMunicipalityFilter(ProceedingJoinPoint joinPoint) throws Throwable {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes)) {
            return joinPoint.proceed();
        }
        Long municipalityId = currentMunicipalityId();
        if (municipalityId == null) {
            return joinPoint.proceed();
        }
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            enableFilter(municipalityId);
            return joinPoint.proceed();
        }
        return proceedInNewTransaction(joinPoint, municipalityId);
    }

    private Object proceedInNewTransaction(ProceedingJoinPoint joinPoint, Long municipalityId)
            throws Throwable {
        TransactionDefinition definition =
                new DefaultTransactionDefinition(TransactionDefinition.PROPAGATION_REQUIRED);
        TransactionStatus status = transactionManager.getTransaction(definition);
        try {
            enableFilter(municipalityId);
            Object result = joinPoint.proceed();
            transactionManager.commit(status);
            return result;
        } catch (Throwable ex) {
            try {
                transactionManager.rollback(status);
            } catch (RuntimeException rollbackEx) {
                ex.addSuppressed(rollbackEx);
            }
            throw ex;
        }
    }

    private void enableFilter(Long municipalityId) {
        Session session;
        try {
            session = entityManager.unwrap(Session.class);
        } catch (RuntimeException ex) {
            throw new MunicipalityFilterException(
                    "Cannot apply the municipality filter because the Hibernate session is unavailable",
                    ex);
        }
        try {
            Filter filter = session.getEnabledFilter(MunicipalityFilter.NAME);
            if (filter == null) {
                filter = session.enableFilter(MunicipalityFilter.NAME);
            }
            filter.setParameter(MunicipalityFilter.PARAMETER, municipalityId);
            registerDisableSynchronization(session);
        } catch (RuntimeException ex) {
            throw new MunicipalityFilterException(
                    "Cannot apply the municipality filter for municipality " + municipalityId, ex);
        }
    }

    private void registerDisableSynchronization(Session session) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()
                || TransactionSynchronizationManager.hasResource(FILTER_SYNCHRONIZATION_KEY)) {
            return;
        }
        TransactionSynchronizationManager.bindResource(FILTER_SYNCHRONIZATION_KEY, Boolean.TRUE);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                try {
                    session.disableFilter(MunicipalityFilter.NAME);
                } catch (RuntimeException ignored) {
                } finally {
                    TransactionSynchronizationManager.unbindResourceIfPossible(FILTER_SYNCHRONIZATION_KEY);
                }
            }
        });
    }

    private Long currentMunicipalityId() {
        try {
            return callerContext.municipalityId();
        } catch (IllegalStateException ex) {
            return null;
        }
    }
}
