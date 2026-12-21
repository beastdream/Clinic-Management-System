package com.clinicmanagement.notification.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.autoconfigure.mail.MailSenderAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HttpMailSenderTest {

    private static final String SECRET = "bi-mat-chi-dung-trong-test";

    private final AtomicReference<String> received = new AtomicReference<>();
    private volatile String reply = "{\"ok\":true}";
    private HttpServer server;
    private HttpMailSender sender;

    /** Giả lập Apps Script: nhận POST, trả 302, kết quả nằm ở địa chỉ thứ hai và chỉ đọc bằng GET. */
    @BeforeEach
    void startRelay() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/exec", ex -> {
            received.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            ex.getResponseHeaders().add("Location", "/ket-qua");
            ex.sendResponseHeaders(302, -1);
            ex.close();
        });
        server.createContext("/ket-qua", ex -> {
            byte[] body = reply.getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders("GET".equals(ex.getRequestMethod()) ? 200 : 405, body.length);
            ex.getResponseBody().write(body);
            ex.close();
        });
        server.start();
        sender = new HttpMailSender(new ObjectMapper(),
                "http://127.0.0.1:" + server.getAddress().getPort() + "/exec", SECRET);
    }

    @AfterEach
    void stopRelay() {
        server.stop(0);
    }

    private MimeMessage message() throws Exception {
        MimeMessage message = sender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
        helper.setFrom("MediCare Clinic <no-reply@medicare-clinic.local>");
        helper.setTo("benhnhan@example.com");
        helper.setSubject("Xác thực email tài khoản");
        helper.setText("Xin chào Nguyễn Văn Đức", "<p>Xin chào <b>Nguyễn Văn Đức</b></p>");
        return message;
    }

    @Test
    @DisplayName("Chuyển đủ người nhận, tiêu đề và nội dung tiếng Việt, đi theo chuyển hướng")
    void sendsMailAndFollowsRedirect() throws Exception {
        sender.send(message());

        JsonNode mail = new ObjectMapper().readTree(received.get());
        assertThat(mail.path("secret").asText()).isEqualTo(SECRET);
        assertThat(mail.path("to").asText()).isEqualTo("benhnhan@example.com");
        assertThat(mail.path("name").asText()).isEqualTo("MediCare Clinic");
        assertThat(mail.path("subject").asText()).isEqualTo("Xác thực email tài khoản");
        assertThat(mail.path("text").asText()).isEqualTo("Xin chào Nguyễn Văn Đức");
        assertThat(mail.path("html").asText()).isEqualTo("<p>Xin chào <b>Nguyễn Văn Đức</b></p>");
    }

    @Test
    @DisplayName("Script từ chối: báo lỗi có lý do, không lộ mã bí mật")
    void reportsRejection() throws Exception {
        reply = "{\"ok\":false,\"error\":\"Hết hạn mức gửi thư trong ngày\"}";
        MimeMessage message = message();

        assertThatThrownBy(() -> sender.send(message)).isInstanceOf(MailException.class)
                .hasMessageContaining("Hết hạn mức gửi thư trong ngày").hasMessageNotContaining(SECRET);
    }

    @Test
    @DisplayName("Nhận trang HTML thay vì JSON (script lỗi, chưa cấp quyền): báo lỗi chứ không coi là đã gửi")
    void treatsHtmlResponseAsFailure() throws Exception {
        reply = "<!DOCTYPE html><html><body>Authorization needed</body></html>";
        MimeMessage message = message();

        assertThatThrownBy(() -> sender.send(message)).isInstanceOf(MailException.class)
                .hasMessageContaining("phản hồi không hợp lệ");
    }

    @Test
    @DisplayName("Chỉ thay JavaMailSender mặc định khi có app.mail.http-url")
    void replacesDefaultSenderOnlyWhenConfigured() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class, MailSenderAutoConfiguration.class))
                .withUserConfiguration(HttpMailSender.class)
                .withPropertyValues("spring.mail.host=smtp.example.com");

        runner.withPropertyValues("app.mail.http-url=").run(context ->
                assertThat(context.getBean(JavaMailSender.class)).isNotInstanceOf(HttpMailSender.class));
        runner.withPropertyValues("app.mail.http-url=https://relay.example/exec").run(context ->
                assertThat(context.getBean(JavaMailSender.class)).isInstanceOf(HttpMailSender.class));
    }
}
