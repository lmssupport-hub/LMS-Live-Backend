package com.example.lms.util;

import java.util.Map;
import java.util.regex.Pattern;

/**
 * Postal code format per country. Keep in sync with POSTAL_RULES in the Angular edit-profile component.
 * Countries without a rule use a generic "letters, digits, space, dash" pattern.
 */
public final class PostalCodeValidator {

    private record Rule(Pattern pattern, String example) {}

    private static final Map<String, Rule> RULES = Map.of(
            "India", new Rule(Pattern.compile("^[1-9][0-9]{5}$"), "600001"),
            "United States", new Rule(Pattern.compile("^[0-9]{5}(-[0-9]{4})?$"), "10001"),
            "United Kingdom", new Rule(Pattern.compile("^[A-Za-z]{1,2}[0-9][A-Za-z0-9]? ?[0-9][A-Za-z]{2}$"), "SW1A 1AA"),
            "Australia", new Rule(Pattern.compile("^[0-9]{4}$"), "2000"),
            "Singapore", new Rule(Pattern.compile("^[0-9]{6}$"), "238823"),
            "Germany", new Rule(Pattern.compile("^[0-9]{5}$"), "10115"),
            "France", new Rule(Pattern.compile("^[0-9]{5}$"), "75001"),
            "Japan", new Rule(Pattern.compile("^[0-9]{3}-?[0-9]{4}$"), "100-0001"),
            "China", new Rule(Pattern.compile("^[0-9]{6}$"), "100000"));

    private static final Pattern GENERIC = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9 -]*$");

    private PostalCodeValidator() {
    }

    /** @return null when valid (or empty), otherwise the message to show. */
    public static String check(String country, String postalCode) {
        if (postalCode == null || postalCode.isBlank()) {
            return null;
        }
        if (country == null || country.isBlank()) {
            return "Select a country before entering the postal code.";
        }
        Rule rule = RULES.get(country);
        if (rule == null) {
            return GENERIC.matcher(postalCode).matches() ? null : "Enter a valid postal code for " + country + ".";
        }
        return rule.pattern().matcher(postalCode).matches()
                ? null
                : "Enter a valid postal code for " + country + " (e.g. " + rule.example() + ").";
    }
}