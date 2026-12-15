package com.example.lms.mail;

import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/** Renders the "sign-up completed" mail from the Angular mail-templates/welcome.html. */
@Component
public class WelcomeEmailTemplate {

    private final MailTemplateLoader loader;
    private final MailBranding branding;

    public WelcomeEmailTemplate(MailTemplateLoader loader, MailBranding branding) {
        this.loader = loader;
        this.branding = branding;
    }

    public String html(String userName) {
        // userName is user data, so it is replaced last: a name containing {{...}} is never expanded.
        return loader.load("welcome", "{{userName}}")
                .replace("{{assetBaseUrl}}", branding.assetBaseUrl())
                .replace("{{socialLinks}}", branding.socialLinks(24))
                .replace("{{userName}}", HtmlUtils.htmlEscape(userName));
    }

    public String text(String userName) {
        return "Hi " + userName + ",\n\n"
                + "Your sign-up on Vativa Hub has been completed successfully!\n\n"
                + "Your account has been created, and you're now ready to explore our learning platform, "
                + "access courses, and make the most of your learning experience.\n\n"
                + "Welcome aboard!\n\n"
                + "The Vativa Hub Team";
    }
}