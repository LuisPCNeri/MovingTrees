package pt.ua.MovingTree.security;

import java.lang.reflect.Method;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.exceptions.AuthorizationDeniedException;

/**
 * Method-level security by role. Every annotated endpoint must be invoked by a
 * session carrying a role that grants the required permission and a
 * municipality, so requests can never fall back to a global data scope.
 */
@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class MethodAuthorizationAspect {
    private final CallerContext callerContext;
    private final PermissionEvaluator permissionEvaluator;

    public MethodAuthorizationAspect(CallerContext callerContext, PermissionEvaluator permissionEvaluator) {
        this.callerContext = callerContext;
        this.permissionEvaluator = permissionEvaluator;
    }

    @Around("@annotation(pt.ua.MovingTree.security.RequiresPermission)")
    public Object authorize(ProceedingJoinPoint joinPoint) throws Throwable {
        RequiresPermission requiresPermission = findAnnotation(joinPoint);
        if (requiresPermission == null) {
            return joinPoint.proceed();
        }
        AppUserRole role = callerContext.role();
        if (callerContext.municipalityId() == null
                || !permissionEvaluator.hasPermission(role, requiresPermission.value())) {
            throw new AuthorizationDeniedException();
        }
        return joinPoint.proceed();
    }

    private RequiresPermission findAnnotation(ProceedingJoinPoint joinPoint) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = AopUtils.getMostSpecificMethod(signature.getMethod(), joinPoint.getTarget().getClass());
        return AnnotatedElementUtils.findMergedAnnotation(method, RequiresPermission.class);
    }
}
