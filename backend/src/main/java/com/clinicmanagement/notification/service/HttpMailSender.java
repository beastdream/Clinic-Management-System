package com.clinicmanagement.notification.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.MissingNode;
import jakarta.mail.Address;
import jakarta.mail.MessagingException;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.lang.Nullable;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Gửi email qua HTTPS cho máy chủ bị chặn cổng SMTP (gói miễn phí của Render chặn 25, 465, 587).
 * Thư được chuyển tới Google Apps Script trong scripts/gmail-relay.gs, script gửi bằng Gmail của người cài.
 * Chỉ bật khi có app.mail.http-url; khi đó thay JavaMailSender mặc định nên các nơi gửi thư không phải đổi gì.
 */
@Component
@ConditionalOnExpression("'${app.mail.http-url:}' != ''")
public class HttpMailSender extends JavaMailSenderImpl {

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            // Apps Script trả kết quả qua một địa chỉ chuyển hướng
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private final ObjectMapper json;
    private final URI url;
    private final String secret;

    public HttpMailSender(ObjectMapper json,
                          @Value("${app.mail.http-url}") String url,
                          @Value("${app.mail.http-secret:}") String secret) {
        this.json = json;
        this.url = URI.create(url.trim());
        this.secret = secret.trim();
    }

    @Override
    protected void doSend(MimeMessage[] messages, @Nullable Object[] originalMessages) throws MailException {
        for (MimeMessage message : messages) {
            try {
                message.saveChanges();
                post(toMail(message));
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new MailSendException("Bị ngắt khi đang gửi email", ex);
            } catch (MessagingException | IOException ex) {
                throw new MailSendException("Không gửi được email qua HTTPS: " + ex.getMessage(), ex);
            }
        }
    }

    private void post(Map<String, String> mail) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(url)
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(mail)))
                .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        JsonNode result = parse(response.body());
        if (!result.path("ok").asBoolean()) {
            throw new MailSendException("Dịch vụ gửi email từ chối: "
                    + result.path("error").asText("phản hồi không hợp lệ, HTTP " + response.statusCode()));
        }
    }

    /** Khi script lỗi hoặc chưa được cấp quyền, Google trả trang HTML chứ không phải JSON. */
    private JsonNode parse(String body) {
        try {
            return json.readTree(body);
        } catch (JsonProcessingException ex) {
            return MissingNode.getInstance();
        }
    }

    private Map<String, String> toMail(MimeMessage message) throws MessagingException, IOException {
        Map<String, String> mail = new LinkedHashMap<>();
        mail.put("secret", secret);
        mail.put("to", Arrays.stream(message.getAllRecipients())
                .map(a -> ((InternetAddress) a).getAddress()).collect(Collectors.joining(",")));
        mail.put("subject", message.getSubject());
        Address[] from = message.getFrom();
        if (from != null && from.length > 0) {
            mail.put("name", ((InternetAddress) from[0]).getPersonal());
        }
        collectBodies(message, mail);
        return mail;
    }

    /** MimeMessageHelper lồng phần chữ thường và HTML trong nhiều lớp multipart. */
    private static void collectBodies(Part part, Map<String, String> mail) throws MessagingException, IOException {
        Object content = part.getContent();
        if (content instanceof Multipart multipart) {
            for (int i = 0; i < multipart.getCount(); i++) {
                collectBodies(multipart.getBodyPart(i), mail);
            }
        } else if (part.isMimeType("text/html")) {
            mail.putIfAbsent("html", content.toString());
        } else if (part.isMimeType("text/plain")) {
            mail.putIfAbsent("text", content.toString());
        }
    }
}
