package com.example.lms.mail;

import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/** Renders the "your admin invited you to a course" mail from the Angular mail-templates/course-enrollment.html. */
@Component
public class CourseEnrollmentEmailTemplate {

    private final MailTemplateLoader loader;
    private final MailBranding branding;

    public CourseEnrollmentEmailTemplate(MailTemplateLoader loader, MailBranding branding) {
        this.loader = loader;
        this.branding = branding;
    }

    /**
     * @param thumbnailUrl the course thumbnail (absolute URL); a missing one falls back to the welcome illustration
     * @param priceText    e.g. "$14"; null or blank for a free course (the amount sentence is then left out)
     */
    public String html(String userName, String courseName, String thumbnailUrl, String priceText) {
        String thumbnail = thumbnailUrl == null || thumbnailUrl.isBlank()
                ? branding.assetBaseUrl() + "/welcome.png"
                : HtmlUtils.htmlEscape(thumbnailUrl);
        // The fee is the one shown in the course list. A free course has no fee sentence.
        String feeClause = priceText == null || priceText.isBlank()
                ? ""
                : " (course fee: <strong>" + HtmlUtils.htmlEscape(priceText) + "</strong>)";

        // The admin-typed course name is replaced before the learner's name, and nothing typed by a user is
        // inserted before the fixed placeholders, so a value containing {{...}} is never expanded.
        return loader.load("course-enrollment", "{{courseName}}")
                .replace("{{assetBaseUrl}}", branding.assetBaseUrl())
                .replace("{{socialLinks}}", branding.socialLinks(22))
                .replace("{{thumbnailUrl}}", thumbnail)
                .replace("{{feeClause}}", feeClause)
                .replace("{{courseName}}", HtmlUtils.htmlEscape(courseName))
                .replace("{{userName}}", HtmlUtils.htmlEscape(userName));
    }

    public String text(String userName, String courseName, String priceText) {
        String fee = priceText == null || priceText.isBlank() ? "" : " (course fee: " + priceText + ")";
        return "Hello " + userName + ",\n\n"
                + "Thank you for choosing Vativa Hub! Your administrator has invited you to the " + courseName
                + " course" + fee + ".\n\n"
                + "Your learning journey starts here! Open your course list, enroll in the course and take the next step "
                + "towards achieving your learning goals.\n\n"
                + "The Vativa Hub Team";
    }
}