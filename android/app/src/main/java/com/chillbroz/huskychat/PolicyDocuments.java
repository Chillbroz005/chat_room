package com.chillbroz.huskychat;

import android.content.Context;
import android.text.Html;
import android.text.Spanned;
import android.text.TextUtils;

import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

final class PolicyDocuments {
    enum Page {
        PRIVACY("Privacy policy", "privacy.html", "Husky privacy request"),
        TERMS("Terms and community rules", "terms.html", "Husky terms enquiry"),
        CHILD_SAFETY("Child safety standards", "child-safety.html", "Urgent Husky child safety report"),
        GRIEVANCES("Grievances and support", "grievances.html", "Husky grievance"),
        DELETION("Delete account", "delete-account.html", "Delete my Husky account");

        final String label;
        final String asset;
        final String emailSubject;

        Page(String label, String asset, String emailSubject) {
            this.label = label;
            this.asset = asset;
            this.emailSubject = emailSubject;
        }
    }

    private final Context context;
    private final JSONObject contacts;

    PolicyDocuments(Context context) {
        this.context = context;
        try {
            contacts = new JSONObject(read("contacts.json"));
        } catch (IOException | org.json.JSONException error) {
            throw new IllegalStateException("The bundled Husky policy configuration is missing.", error);
        }
    }

    String version() {
        return contacts.optString("version");
    }

    String supportName() {
        return contacts.optString("supportName");
    }

    String supportEmail() {
        return contacts.optString("supportEmail");
    }

    Spanned body(Page page) throws IOException {
        String html = read(page.asset);
        int start = html.indexOf("<main>");
        int end = html.indexOf("</main>");
        if (start < 0 || end <= start) throw new IOException("Missing policy content.");
        String content = html.substring(start + "<main>".length(), end)
            .replaceFirst("(?s)<p class=\"brand\">.*?</p>\\s*<h1>.*?</h1>", "")
            .replaceFirst("(?s)<p><a href=\"index\\.html\">.*?</a></p>\\s*$", "");
        String effectiveDate = contacts.optString("effectiveDate");
        if (!contacts.optString("legalOperatorName").isBlank()
            && !contacts.optString("grievanceOfficer").isBlank()
            && !contacts.optString("childSafetyContact").isBlank()
            && effectiveDate.matches("\\d{4}-\\d{2}-\\d{2}")) {
            content = content.replaceFirst("(?s)<p data-status>.*?</p>", "<p>Effective " + effectiveDate + "</p>");
        }
        StringBuilder details = new StringBuilder();
        appendContact(details, "Operator", contacts.optString("legalOperatorName"));
        appendContact(details, "Correspondence address", contacts.optString("correspondenceAddress"));
        appendContact(details, "Grievance Officer", contacts.optString("grievanceOfficer"));
        appendContact(details, "Child safety contact", contacts.optString("childSafetyContact"));
        appendContact(details, supportName(), supportEmail());
        return Html.fromHtml(content.replaceFirst("<div data-contacts[^>]*></div>",
            java.util.regex.Matcher.quoteReplacement(details.toString())), Html.FROM_HTML_MODE_COMPACT);
    }

    private static void appendContact(StringBuilder out, String label, String value) {
        if (value.isBlank()) return;
        out.append("<p><b>").append(TextUtils.htmlEncode(label)).append("</b> ")
            .append(TextUtils.htmlEncode(value)).append("</p>");
    }

    private String read(String asset) throws IOException {
        try (var stream = context.getAssets().open(asset);
             var reader = new java.io.InputStreamReader(stream, StandardCharsets.UTF_8)) {
            char[] buffer = new char[4096];
            var content = new StringBuilder();
            int count;
            while ((count = reader.read(buffer)) != -1) content.append(buffer, 0, count);
            return content.toString();
        }
    }
}
