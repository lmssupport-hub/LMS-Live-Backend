package com.example.lms.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/** Renders the admin "Invite People" mail from the Angular mail-templates/invite.html. */
@Component
public class InviteEmailTemplate {

    private final MailTemplateLoader loader;
    private final String assetBaseUrl;
    private final String linkedinUrl;
    private final String instagramUrl;
    private final String facebookUrl;

    public InviteEmailTemplate(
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

    public String html(String signupLink, String roleName, int expiryMinutes) {
        String article = !roleName.isEmpty() && "aeiouAEIOU".indexOf(roleName.charAt(0)) >= 0 ? "an" : "a";
        String socialLinks = icon(linkedinUrl, "linkedin.png", "LinkedIn")
                + icon(instagramUrl, "instagram.png", "Instagram")
                + icon(facebookUrl, "facebook.png", "Facebook");

        // roleName is replaced last, so a role name containing {{...}} is never expanded.
        return loader.load("invite", "{{signupLink}}")
                .replace("{{assetBaseUrl}}", HtmlUtils.htmlEscape(assetBaseUrl))
                .replace("{{socialLinks}}", socialLinks)
                .replace("{{signupLink}}", HtmlUtils.htmlEscape(signupLink))
                .replace("{{expiryHours}}", String.valueOf(expiryHours(expiryMinutes)))
                .replace("{{article}}", article)
                .replace("{{roleName}}", HtmlUtils.htmlEscape(roleName));
    }

    /** Plain-text part, for mail clients that do not show HTML. */
    public String text(String signupLink, String roleName, int expiryMinutes) {
        return "You've been invited to join Vativa Hub with the role: " + roleName + "\n\n"
                + "Join Vativa Hub: " + signupLink + "\n\n"
                + "This link will be valid for " + expiryHours(expiryMinutes) + " hours.";
    }

    private int expiryHours(int expiryMinutes) {
        return Math.max(1, expiryMinutes / 60);
    }

    // A network without a configured URL is left out instead of linking to a dead page.
    private String icon(String url, String file, String label) {
        if (url == null || url.isBlank()) {
            return "";
        }
        return "<td style=\"padding-left:8px;\"><a href=\"" + HtmlUtils.htmlEscape(url) + "\" target=\"_blank\">"
                + "<img src=\"" + HtmlUtils.htmlEscape(assetBaseUrl) + "/" + file + "\" width=\"18\" height=\"18\" alt=\""
                + label + "\" style=\"display:block;border:0;\"></a></td>";
    }
}