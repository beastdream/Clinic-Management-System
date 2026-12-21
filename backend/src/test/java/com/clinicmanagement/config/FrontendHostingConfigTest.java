package com.clinicmanagement.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class FrontendHostingConfigTest {

    @TempDir
    Path frontend;

    private MockMvc mvc;

    @BeforeEach
    void setUp() throws Exception {
        Files.writeString(frontend.resolve("index.html"), "TRANG-CHU");
        Files.createDirectories(frontend.resolve("assets"));
        Files.writeString(frontend.resolve("assets/app-abc.js"), "JS");

        var context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        TestPropertyValues.of("app.frontend-dir=" + frontend.toString().replace('\\', '/')).applyTo(context);
        context.register(ApiStub.class, FrontendHostingConfig.class);
        context.refresh();
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void phucVuGiaoDienKhongCanDangNhap() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
        mvc.perform(get("/portal/appointments")).andExpect(status().isOk()).andExpect(content().string("TRANG-CHU"));
        mvc.perform(get("/assets/app-abc.js")).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=31536000, public, immutable"));
    }

    @Test
    void fileKhongTonTaiTraVe404ThayViTrangChu() throws Exception {
        mvc.perform(get("/assets/khong-co.js")).andExpect(status().isNotFound());
        mvc.perform(get("/khong-co.png")).andExpect(status().isNotFound());
    }

    @Test
    void khongMoApiChoNguoiChuaDangNhap() throws Exception {
        mvc.perform(get("/api/v1/bi-mat")).andExpect(status().isForbidden());
        mvc.perform(post("/portal")).andExpect(status().isForbidden());
    }

    @Test
    void maHoaDuongDanKhongLachDuocKiemTraDangNhap() throws Exception {
        mvc.perform(get(URI.create("/%61pi/v1/bi-mat"))).andExpect(status().isForbidden());
    }

    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    @RestController
    static class ApiStub {
        @GetMapping("/api/v1/bi-mat")
        String secret() {
            return "BI-MAT";
        }

        @Bean
        SecurityFilterChain apiChain(HttpSecurity http) throws Exception {
            return http.csrf(csrf -> csrf.disable()).authorizeHttpRequests(auth -> auth.anyRequest().authenticated()).build();
        }
    }
}
