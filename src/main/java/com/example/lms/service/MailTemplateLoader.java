package com.example.lms.service;

import com.example.lms.exception.ApiException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/** Loads a mail design from the Angular app: public/mail-templates/{name}.html */
@Slf4j
@Component
public class MailTemplateLoader {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    // HTTP/1.1 on purpose: Java's default asks plain http servers to upgrade to HTTP/2,
    // and the Angular dev server never answers such a request.
    private final HttpClient client = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(TIMEOUT)
            .build();
    private final String baseUrl;

    public MailTemplateLoader(@Value("${app.mail.template-base-url}") String baseUrl) {
        this.baseUrl = baseUrl;
    }

    /**
     * @param requiredPlaceholder text the real template always has. A static host can answer a
     *                            missing file with index.html and status 200, which must not be mailed.
     */
    public String load(String name, String requiredPlaceholder) {
        String url = baseUrl + "/" + name + ".html";
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(TIMEOUT).build();
            HttpResponse<String> response =
                    client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() == 200 && response.body().contains(requiredPlaceholder)) {
                return response.body();
            }
            log.error("Mail template not usable: {} (status {})", url, response.statusCode());
        } catch (IOException e) {
            log.error("Mail template fetch failed: {} ({})", url, e.toString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        throw new ApiException("Unable to send the mail. Please try again later.", HttpStatus.INTERNAL_SERVER_ERROR);
    }
}