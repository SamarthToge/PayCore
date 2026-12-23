package com.SamarthToge.PayCore.observability;

import com.SamarthToge.PayCore.security.AuthenticatedUser;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;

/**
 * Spring AOP aspect recording execution latency metrics and structured audit trails for service calls.
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class ServiceAuditAspect {

    private final ObjectProvider<MeterRegistry> meterRegistryProvider;

    @Around("execution(public * com.SamarthToge.PayCore.service..*(..))")
    public Object auditAndMeasure(ProceedingJoinPoint joinPoint) throws Throwable {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        String serviceName = signature.getDeclaringType().getSimpleName();
        String methodName = signature.getName();
        Method method = signature.getMethod();
        Audited audited = method.getAnnotation(Audited.class);

        long startNanos = System.nanoTime();
        String outcome = "SUCCESS";
        try {
            return joinPoint.proceed();
        } catch (Throwable ex) {
            outcome = "FAILURE";
            throw ex;
        } finally {
            long durationNanos = System.nanoTime() - startNanos;
            long durationMs = TimeUnit.NANOSECONDS.toMillis(durationNanos);
            recordTimer(serviceName, methodName, outcome, durationNanos);

            String requestId = MDC.get(RequestCorrelationFilter.MDC_KEY);
            String actor = resolveActor();
            if (audited != null) {
                log.info("AUDIT action={} target={}.{} actor={} outcome={} durationMs={} requestId={}",
                        audited.action(), serviceName, methodName, actor, outcome, durationMs, requestId);
            } else if ("FAILURE".equals(outcome)) {
                log.warn("SERVICE_FAILURE target={}.{} actor={} durationMs={} requestId={}",
                        serviceName, methodName, actor, durationMs, requestId);
            } else {
                log.debug("SERVICE_OK target={}.{} actor={} durationMs={} requestId={}",
                        serviceName, methodName, actor, durationMs, requestId);
            }
        }
    }

    private void recordTimer(String serviceName, String methodName, String outcome, long durationNanos) {
        MeterRegistry registry = meterRegistryProvider.getIfAvailable();
        if (registry != null) {
            Timer.builder("paycore.service.latency")
                    .tag("service", serviceName)
                    .tag("method", methodName)
                    .tag("outcome", outcome)
                    .register(registry)
                    .record(durationNanos, TimeUnit.NANOSECONDS);
        }
    }

    private String resolveActor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof AuthenticatedUser user) {
            return user.userId().toString();
        }
        return "system";
    }
}
