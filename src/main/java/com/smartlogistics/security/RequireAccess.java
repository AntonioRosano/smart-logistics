package com.smartlogistics.security;

import com.smartlogistics.model.Role;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares RBAC and optional resource-ownership requirements on a controller
 * endpoint.
 * Intercepted at runtime by SecurityReferenceMonitorAspect (Spring AOP).
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequireAccess { // define a custom annotation that will be used to annotate the controller
                                  // endpoints that require authentication and authorization

    Role[] roles(); // define the roles that are allowed to access the resource

    boolean checkOwnership() default false; // check if the authenticated user is the owner of the resource
}
