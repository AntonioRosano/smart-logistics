package com.smartlogistics.security;

import com.smartlogistics.model.Role;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares RBAC and optional resource-ownership requirements on a controller endpoint.
 * Intercepted at runtime by SecurityReferenceMonitorAspect (Spring AOP).
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequireAccess {

    Role[] roles();

    boolean checkOwnership() default false;
}
