package com.example.lms.mail;

import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/** Renders the "you enrolled yourself in a course" mail from the Angular mail-templates/self-enrollment.html. */
@Component
public class SelfEnrollmentEmailTemplate {

    private final MailTemplateLoader loader;
    private final MailBranding branding;

    public SelfEnrollmentEmailTemplate(MailTemplateLoader loader, MailBranding branding) {
        this.loader = loader;
        this.branding = branding;
    }

    /**
     * @param thumbnailUrl the course thumbnail (absolute URL); a missing one falls back to the welcome illustration
     * @param paidText     amount the learner paid, e.g. "$14"; null or blank for a free course (no payment sentence)
     */
    public String html(String userName, String courseName, String thumbnailUrl, String paidText) {
        String thumbnail = thumbnailUrl == null || thumbnailUrl.isBlank()
                ? branding.assetBaseUrl() + "/welcome.png"
                : HtmlUtils.htmlEscape(thumbnailUrl);
        boolean paid = paidText != null && !paidText.isBlank();
        String paymentClause = paid
                ? " Your payment of <strong>" + HtmlUtils.htmlEscape(paidText)
                  + "</strong> has been successfully received, and you"
                : " You";

        // The course name and learner name are user input, so they are replaced last:
        // a value containing {{...}} is never expanded.
        return loader.load("self-enrollment", "{{courseName}}")
                .replace("{{assetBaseUrl}}", branding.assetBaseUrl())
                .replace("{{socialLinks}}", branding.socialLinks(22))
                .replace("{{thumbnailUrl}}", thumbnail)
                .replace("{{paymentClause}}", paymentClause)
                .replace("{{usedNoun}}", paid ? "purchase" : "enrollment")
                .replace("{{courseNoun}}", paid ? "purchased course" : "course")
                .replace("{{courseName}}", HtmlUtils.htmlEscape(courseName))
                .replace("{{userName}}", HtmlUtils.htmlEscape(userName));
    }

    public String text(String userName, String courseName, String paidText) {
        boolean paid = paidText != null && !paidText.isBlank();
        return "Hello " + userName + ",\n\n"
                + "Thank you for choosing Vativa Hub! "
                + (paid ? "Your payment of " + paidText + " has been successfully received, and you" : "You")
                + " have now been enrolled in the " + courseName + " course which is now ready for you to explore.\n\n"
                + "Your learning journey begins with one click. Don't wait - access your course and start learning today!\n\n"
                + "The Vativa Hub Team";
    }
}