package com.hic.config;

import com.hic.service.ErrorJournal;
import com.hic.util.TenantContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

@Component
@RequiredArgsConstructor
public class ApiErrorJournalInterceptor implements HandlerInterceptor, WebMvcConfigurer {
    private final ObjectProvider<ErrorJournal> journals;
    private static final String CAUSE = ApiErrorJournalInterceptor.class.getName() + ".cause";

    @Override
    public void extendHandlerExceptionResolvers(List<HandlerExceptionResolver> resolvers) {
        resolvers.add(0, (request, response, handler, cause) -> {
            request.setAttribute(CAUSE, cause);
            return null; // Keep the existing handler and its response.
        });
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/api/**").excludePathPatterns("/api/error-log/**", "/api/backup-progress/**");
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        int status = response.getStatus();
        Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        if (status < 400 || TenantContext.getTenantId() == null || !(pattern instanceof String route)) return;
        // Only mapped route templates are eligible; query values, tokens and raw paths are never included.
        String method = switch (request.getMethod()) {
            case "GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS" -> request.getMethod();
            default -> "HTTP";
        };
        String operation = method + " " + route;
        String message = switch (status) {
            case 400, 422 -> "Göndərilən məlumat qəbul edilmədi.";
            case 401, 403 -> "Əməliyyata giriş təsdiqlənmədi.";
            case 404 -> "Sorğunun aid olduğu məlumat tapılmadı.";
            case 409 -> "Məlumatın cari vəziyyəti ilə ziddiyyət yarandı.";
            case 413 -> "Yüklənən fayl ölçü həddini keçir.";
            case 429 -> "Qısa müddətdə çox sayda sorğu göndərildi.";
            case 502, 503, 504 -> "Əlaqəli xidmət sorğunu tamamlaya bilmədi.";
            default -> status >= 500 ? "Server əməliyyatı tamamlaya bilmədi." : "Sorğu yerinə yetirilmədi.";
        };
        Throwable cause = request.getAttribute(CAUSE) instanceof Throwable captured ? captured : ex;
        journals.ifAvailable(journal -> journal.httpFailure(
                route.startsWith("/api/settings/backup") ? ErrorJournal.Source.BACKUP : ErrorJournal.Source.API,
                operation, message, status, cause));
    }
}
