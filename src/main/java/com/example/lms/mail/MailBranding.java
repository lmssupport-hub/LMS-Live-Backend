package com.example.lms.mail;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/**
 * Shared bits of every branded mail: where the images live (Angular public/imgcomponent/mail)
 * and the "Stay Connected" social icons. Each mail template class uses this instead of repeating it.
 */
@Slf4j
@Component
public class MailBranding {

    private final String assetBaseUrl;
    private final String linkedinUrl;
    private final String instagramUrl;
    private final String facebookUrl;

    public MailBranding(
            @Value("${app.mail.asset-base-url}") String assetBaseUrl,
            @Value("${app.mail.linkedin-url:}") String linkedinUrl,
            @Value("${app.mail.instagram-url:}") String instagramUrl,
            @Value("${app.mail.facebook-url:}") String facebookUrl) {
        // Drop a trailing "/" so "<base>/<file>" never becomes "<base>//<file>".
        this.assetBaseUrl = assetBaseUrl.replaceAll("/+$", "");
        this.linkedinUrl = linkedinUrl;
        this.instagramUrl = instagramUrl;
        this.facebookUrl = facebookUrl;
    }

    @PostConstruct
    void checkAssetBaseUrl() {
        log.info("Mail images are loaded from: {}", assetBaseUrl);
        if (assetBaseUrl.contains("localhost") || assetBaseUrl.contains("127.0.0.1")) {
            log.warn("app.mail.asset-base-url points to localhost. Mail clients cannot load images from it. "
                    + "Use the public site URL, e.g. https://vativa-lms.netlify.app/imgcomponent/mail");
        }
        if (!assetBaseUrl.endsWith("/mail")) {
            log.warn("app.mail.asset-base-url '{}' does not end with /mail. "
                    + "The images are in imgcomponent/mail, so they may not load.", assetBaseUrl);
        }
    }

    /** Value for the {{assetBaseUrl}} placeholder. */
    public String assetBaseUrl() {
        return HtmlUtils.htmlEscape(assetBaseUrl);
    }

    /** Value for the {{socialLinks}} placeholder: one table cell per network that has a URL configured. */
    public String socialLinks(int iconSize) {
        return icon(linkedinUrl, "linkedin.png", "LinkedIn", iconSize)
                + icon(instagramUrl, "instagram.png", "Instagram", iconSize)
                + icon(facebookUrl, "facebook.png", "Facebook", iconSize);
    }

    // A network without a configured URL is left out instead of linking to a dead page.
    private String icon(String url, String file, String label, int size) {
        if (url == null || url.isBlank()) {
            return "";
        }
        return "<td style=\"padding-left:8px;\"><a href=\"" + HtmlUtils.htmlEscape(url) + "\" target=\"_blank\">"
                + "<img src=\"" + HtmlUtils.htmlEscape(assetBaseUrl) + "/" + file + "\" width=\"" + size
                + "\" height=\"" + size + "\" alt=\"" + label + "\" style=\"display:block;border:0;\"></a></td>";
    }
}