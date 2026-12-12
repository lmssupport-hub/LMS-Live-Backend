package com.example.lms.mail;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/** Renders the 2FA verification-code mail from the Angular mail-templates/otp.html. */
@Component
public class OtpEmailTemplate {

    private final MailTemplateLoader loader;
    private final String assetBaseUrl;
    private final String linkedinUrl;
    private final String instagramUrl;
    private final String facebookUrl;

    public OtpEmailTemplate(
            MailTemplateLoader loader,
            @Value("${app.mail.asset-base-url}") String assetBaseUrl,
            @Value("${app.mail.linkedin-url:}") String linkedinUrl,
            @Value("${app.mail.instagram-url:}") String instagramUrl,
            @Value("${app.mail.facebook-url:}") String facebookUrl) {
        this.loader = loader;
        this.assetBaseUrl = assetBaseUrl;
        this.linkedinUrl = linkedinUrl;
        this.instagramUrl = instagramUrl;
        this.facebookUrl = facebookUrl;
    }

    public String html(String userName, String otp, String actionLabel, int expiryMinutes) {
        String socialLinks = icon(linkedinUrl, "linkedin.png", "LinkedIn")
                + icon(instagramUrl, "instagram.png", "Instagram")
                + icon(facebookUrl, "facebook.png", "Facebook");

        // userName is user data, so it is replaced last: a name containing {{...}} is never expanded.
        return loader.load("otp", "{{otp}}")
                .replace("{{socialLinks}}", socialLinks)
                .replace("{{expiryMinutes}}", String.valueOf(expiryMinutes))
                .replace("{{actionLabel}}", HtmlUtils.htmlEscape(actionLabel))
                .replace("{{otp}}", HtmlUtils.htmlEscape(otp))
                .replace("{{userName}}", HtmlUtils.htmlEscape(userName));
    }

    public String text(String userName, String otp, int expiryMinutes) {
        return "Hello " + userName + ",\n\n"
                + "Your Vativa Hub verification code is " + otp + "\n\n"
                + "- Valid for " + expiryMinutes + " minutes.\n"
                + "- Do not share this code with anyone.\n"
                + "- If you didn't request this code, please ignore this email and secure your account.\n\n"
                + "The Vativa Hub Team";
    }

    private String icon(String url, String file, String label) {
        if (url == null || url.isBlank()) {
            return "";
        }
        return "<td style=\"padding-left:8px;\"><a href=\"" + HtmlUtils.htmlEscape(url) + "\" target=\"_blank\">"
                + "<img src=\"" + HtmlUtils.htmlEscape(assetBaseUrl) + "/" + file + "\" width=\"18\" height=\"18\" alt=\""
                + label + "\" style=\"display:block;border:0;\"></a></td>";
    }
}