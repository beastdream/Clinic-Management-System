package com.clinicmanagement.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

import java.io.IOException;
import java.time.Duration;
import java.util.List;

/**
 * Phục vụ giao diện React đã build cùng địa chỉ với API khi chạy bằng Docker / Render.
 * Chỉ bật khi có cấu hình app.frontend-dir, nên môi trường dev (Vite) không bị ảnh hưởng.
 */
@Configuration
@ConditionalOnProperty("app.frontend-dir")
public class FrontendHostingConfig implements WebMvcConfigurer {

    /** Các đường dẫn thuộc về máy chủ: luôn do SecurityConfig kiểm soát, không bao giờ trả về giao diện. */
    private static final List<String> SERVER_PATHS = List.of("/api", "/actuator", "/v3", "/swagger-ui", "/error");

    private final String frontendDir;

    public FrontendHostingConfig(@Value("${app.frontend-dir}") String frontendDir) {
        this.frontendDir = frontendDir.endsWith("/") ? frontendDir : frontendDir + "/";
    }

    static boolean isServerPath(String path) {
        return SERVER_PATHS.stream().anyMatch(path::startsWith);
    }

    private static String decodedPath(HttpServletRequest request) {
        String pathInfo = request.getPathInfo();
        return pathInfo == null ? request.getServletPath() : request.getServletPath() + pathInfo;
    }

    @Bean
    @Order(1)
    public SecurityFilterChain frontendFilterChain(HttpSecurity http) throws Exception {
        // Dùng đường dẫn đã giải mã chứ không dùng requestURI: "/%61pi/..." cũng là "/api/..." và phải được SecurityConfig kiểm tra
        RequestMatcher frontendOnly = request -> !isServerPath(decodedPath(request))
                && ("GET".equals(request.getMethod()) || "HEAD".equals(request.getMethod()));
        http.securityMatcher(frontendOnly)
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
        return http.build();
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/").setViewName("forward:/index.html");
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // Tên file trong /assets có mã băm theo nội dung nên cho phép trình duyệt lưu lâu dài
        registry.addResourceHandler("/assets/**")
                .addResourceLocations(new FileSystemResource(frontendDir + "assets/"))
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
        registry.addResourceHandler("/**")
                .addResourceLocations(new FileSystemResource(frontendDir))
                .setCacheControl(CacheControl.noCache())
                .resourceChain(true)
                .addResolver(new ReactRouteResolver());
    }

    /** Đường dẫn của React Router (vd: /portal/appointments) không phải là file thật nên trả về index.html. */
    private static final class ReactRouteResolver extends PathResourceResolver {
        @Override
        protected Resource getResource(String resourcePath, Resource location) throws IOException {
            Resource found = super.getResource(resourcePath, location);
            if (found != null || isServerPath("/" + resourcePath) || resourcePath.contains(".")) {
                return found;
            }
            return super.getResource("index.html", location);
        }
    }
}
