package com.example.lms.mail;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/** Renders the "your certificate is ready" mail from the Angular mail-templates/certificate-issued.html. */
@Component
public class CertificateIssuedEmailTemplate {

    private final MailTemplateLoader loader;
    private final MailBranding branding;
    private final String certificateUrl;

    public CertificateIssuedEmailTemplate(MailTemplateLoader loader, MailBranding branding,
                                          @Value("${app.frontend.base-url}") String frontendBaseUrl) {
        this.loader = loader;
        this.branding = branding;
        this.certificateUrl = frontendBaseUrl.replaceAll("/+$", "") + "/learner-dashboard/my-certificate";
    }

    /** @param thumbnailUrl the completed course's thumbnail (absolute URL); a missing one falls back to the welcome illustration */
    public String html(String userName, String courseName, String thumbnailUrl) {
        String thumbnail = thumbnailUrl == null || thumbnailUrl.isBlank()
                ? branding.assetBaseUrl() + "/welcome.png"
                : HtmlUtils.htmlEscape(thumbnailUrl);

        // The course name and the learner's name are typed by users, so they are replaced last:
        // a value containing {{...}} is never expanded.
        return loader.load("certificate-issued", "{{courseName}}")
                .replace("{{assetBaseUrl}}", branding.assetBaseUrl())
                .replace("{{socialLinks}}", branding.socialLinks(22))
                .replace("{{certificateUrl}}", HtmlUtils.htmlEscape(certificateUrl))
                .replace("{{thumbnailUrl}}", thumbnail)
                .replace("{{courseName}}", HtmlUtils.htmlEscape(courseName))
                .replace("{{userName}}", HtmlUtils.htmlEscape(userName));
    }

    public String text(String userName, String courseName) {
        return "Hello " + userName + ",\n\n"
                + "Congratulations! You've successfully earned your certificate!\n\n"
                + "You have successfully completed the " + courseName + " course on Vativa Hub. "
                + "Your certificate has been officially issued in recognition of your dedication, hard work, "
                + "and commitment to learning.\n\n"
                + "Download your certificate: " + certificateUrl + "\n\n"
                + "The Vativa Hub Team";
    }
}