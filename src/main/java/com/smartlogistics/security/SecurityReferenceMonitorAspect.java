package com.smartlogistics.security;

import com.smartlogistics.exception.AccessDeniedException;
import com.smartlogistics.exception.AuthenticationException;
import com.smartlogistics.exception.ResourceNotFoundException;
import com.smartlogistics.model.Role;
import com.smartlogistics.model.Shipment;
import com.smartlogistics.repository.ShipmentRepository;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.PathVariable;

import java.lang.reflect.Parameter;
import java.util.Arrays;

/**
 * Reference Monitor pattern implemented via Spring AOP.
 * Intercepts every method annotated with @RequireAccess before execution,
 * enforcing RBAC roles and optional database ownership checks.
 */
@Aspect
@Component
public class SecurityReferenceMonitorAspect {

    private final ShipmentRepository shipmentRepository;

    public SecurityReferenceMonitorAspect(ShipmentRepository shipmentRepository) {
        this.shipmentRepository = shipmentRepository;
    }

    @Before("@annotation(requireAccess)")
    public void enforceAccess(JoinPoint joinPoint, RequireAccess requireAccess) {
        AuthenticatedUser user = SecurityContext.getCurrentUser();
        if (user == null) {
            throw new AuthenticationException("Authentication required");
        }

        boolean roleAllowed = Arrays.asList(requireAccess.roles()).contains(user.role());
        if (!roleAllowed) {
            throw new AccessDeniedException("Access denied for role " + user.role());
        }

        if (requireAccess.checkOwnership() && user.role() != Role.ADMIN) {
            Long shipmentId = extractShipmentId(joinPoint);
            if (shipmentId == null) {
                throw new AccessDeniedException("Unable to verify shipment ownership");
            }
            Shipment shipment = shipmentRepository.findById(shipmentId)
                    .orElseThrow(() -> new ResourceNotFoundException("Shipment not found: " + shipmentId));

            boolean isOwner = switch (user.role()) {
                case CLIENT -> user.userId().equals(shipment.getClientId());
                case COURIER -> user.userId().equals(shipment.getCourierId());
                case ADMIN -> true;
            };

            if (!isOwner) {
                throw new AccessDeniedException("Access denied: you do not own shipment " + shipmentId);
            }
        }
    }

    private Long extractShipmentId(JoinPoint joinPoint) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Parameter[] parameters = signature.getMethod().getParameters();
        Object[] args = joinPoint.getArgs();

        for (int i = 0; i < parameters.length; i++) {
            PathVariable pathVariable = parameters[i].getAnnotation(PathVariable.class);
            if (pathVariable != null && args[i] instanceof Long id) {
                String varName = !pathVariable.value().isEmpty()
                        ? pathVariable.value()
                        : (!pathVariable.name().isEmpty() ? pathVariable.name() : parameters[i].getName());
                if ("id".equals(varName)) {
                    return id;
                }
            }
        }
        return null;
    }
}
