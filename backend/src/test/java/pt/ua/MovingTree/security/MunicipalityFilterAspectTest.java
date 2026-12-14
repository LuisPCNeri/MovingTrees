package pt.ua.MovingTree.security;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;
import org.aspectj.lang.ProceedingJoinPoint;
import org.hibernate.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import pt.ua.MovingTree.exceptions.MunicipalityFilterException;

@ExtendWith(MockitoExtension.class)
class MunicipalityFilterAspectTest {
    @Mock
    private EntityManager entityManager;
    @Mock
    private CallerContext callerContext;
    @Mock
    private PlatformTransactionManager transactionManager;
    @Mock
    private ProceedingJoinPoint joinPoint;

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
        TransactionSynchronizationManager.setActualTransactionActive(false);
    }

    @Test
    @DisplayName("Fails closed when the Hibernate session cannot be resolved")
    void failsClosedWhenSessionCannotBeResolved() throws Throwable {
        MunicipalityFilterAspect aspect =
                new MunicipalityFilterAspect(entityManager, callerContext, transactionManager);
        MockHttpServletRequest request = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        when(callerContext.municipalityId()).thenReturn(42L);
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        when(entityManager.unwrap(Session.class)).thenThrow(new PersistenceException("no session"));

        assertThrows(MunicipalityFilterException.class, () -> aspect.applyMunicipalityFilter(joinPoint));

        verify(joinPoint, never()).proceed();
    }
}
