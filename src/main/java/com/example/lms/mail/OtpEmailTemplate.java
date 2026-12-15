package com.example.lms.mail;

import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/** Renders the 2FA verification-code mail from the Angular mail-templates/otp.html. */
@Component
public class OtpEmailTemplate {

    private final MailTemplateLoader loader;
    private final MailBranding branding;

    public OtpEmailTemplate(MailTemplateLoader loader, MailBranding branding) {
        this.loader = loader;
        this.branding = branding;
    }

    public String html(String userName, String otp, String actionLabel, int expiryMinutes) {
        // userName is user data, so it is replaced last: a name containing {{...}} is never expanded.
        return loader.load("otp", "{{otp}}")
                .replace("{{assetBaseUrl}}", branding.assetBaseUrl())
                .replace("{{socialLinks}}", branding.socialLinks(18))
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
}