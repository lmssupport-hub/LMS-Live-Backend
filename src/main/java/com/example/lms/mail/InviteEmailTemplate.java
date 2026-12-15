package com.example.lms.mail;

import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/** Renders the admin "Invite People" mail from the Angular mail-templates/invite.html. */
@Component
public class InviteEmailTemplate {

    private final MailTemplateLoader loader;
    private final MailBranding branding;

    public InviteEmailTemplate(MailTemplateLoader loader, MailBranding branding) {
        this.loader = loader;
        this.branding = branding;
    }

    public String html(String signupLink, String roleName, int expiryMinutes) {
        String article = !roleName.isEmpty() && "aeiouAEIOU".indexOf(roleName.charAt(0)) >= 0 ? "an" : "a";
        // roleName is replaced last, so a role name containing {{...}} is never expanded.
        return loader.load("invite", "{{signupLink}}")
                .replace("{{assetBaseUrl}}", branding.assetBaseUrl())
                .replace("{{socialLinks}}", branding.socialLinks(18))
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
}