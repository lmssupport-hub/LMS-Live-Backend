package com.example.lms.mail;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/** Renders the "new plan / special offer" mail from the Angular mail-templates/offer.html. */
@Component
public class OfferEmailTemplate {

    private final MailTemplateLoader loader;
    private final MailBranding branding;
    private final String plansUrl;

    public OfferEmailTemplate(MailTemplateLoader loader, MailBranding branding,
                              @Value("${app.frontend.base-url}") String frontendBaseUrl) {
        this.loader = loader;
        this.branding = branding;
        this.plansUrl = frontendBaseUrl.replaceAll("/+$", "") + "/plans";
    }

    public String plansUrl() {
        return plansUrl;
    }

    public String html(String userName, String packageName) {
        // userName and packageName are user input, so they are replaced last: a value containing {{...}}
        // is never expanded.
        return loader.load("offer", "{{userName}}")
                .replace("{{assetBaseUrl}}", branding.assetBaseUrl())
                .replace("{{socialLinks}}", branding.socialLinks(24))
                .replace("{{plansUrl}}", HtmlUtils.htmlEscape(plansUrl))
                .replace("{{packageName}}", HtmlUtils.htmlEscape(packageName))
                .replace("{{userName}}", HtmlUtils.htmlEscape(userName));
    }

    public String text(String userName, String packageName) {
        return "Hello " + userName + ",\n\n"
                + "Exciting news! We have a special offer waiting for you at Vativa Hub. "
                + "Our new " + packageName + " plan is now live.\n\n"
                + "Renew your LMS subscription or upgrade to a better plan and enjoy more learning opportunities, "
                + "enhanced features, and uninterrupted platform access.\n\n"
                + "View plans: " + plansUrl + "\n\n"
                + "The Vativa Hub Team";
    }
}