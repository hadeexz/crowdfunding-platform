package com.hadee.crowdfunding_platform.mail;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.hadee.crowdfunding_platform.exception.EmailSendException;

// Calls our Google Apps Script over HTTPS, which sends the email from Gmail
@Component
public class AppsScriptEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(AppsScriptEmailSender.class);
    private static final String FAILED = "Could not send the email. Please try again later.";

    private final String url;
    private final String secret;

    // Google answers with a redirect, so the client must follow it
    private final HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public AppsScriptEmailSender(@Value("${givelives.mail.url:}") String url,
                                 @Value("${givelives.mail.secret:}") String secret) {
        this.url = url;
        this.secret = secret;
    }

    @Override
    public void sendCode(String to, String code) {
        if (url.isBlank() || secret.isBlank()) {
            log.error("Email is not set up: MAIL_SCRIPT_URL or MAIL_SCRIPT_SECRET is missing");
            throw new EmailSendException(FAILED);
        }

        String json = "{\"secret\":" + quote(secret)
                + ",\"to\":" + quote(to)
                + ",\"code\":" + quote(code) + "}";

        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(30))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() != 200 || !"sent".equals(response.body().trim())) {
                log.error("Mail script did not send. Status {}", response.statusCode());
                throw new EmailSendException(FAILED);
            }
        } catch (IOException ex) {
            log.error("Could not reach the mail script: {}", ex.getMessage());
            throw new EmailSendException(FAILED);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new EmailSendException(FAILED);
        }
    }

    // Puts text inside JSON quotes safely
    private static String quote(String text) {
        return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
