package pt.ua.MovingTree.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares the role-derived permission required to invoke an endpoint. The
 * method-level authorization aspect rejects callers that lack the permission or
 * whose session has no municipality.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequiresPermission {
    Permission value();
}
