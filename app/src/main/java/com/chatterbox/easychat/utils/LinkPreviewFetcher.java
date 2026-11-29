package com.chatterbox.easychat.utils;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sender-only link metadata fetch. The receiver never opens a connection; the
 * sender stores the small result with the message at send time.
 */
public final class LinkPreviewFetcher {

    private static final Logger LOG = Logger.getLogger("LinkPreviewFetcher");
    private static final int TIMEOUT_MS = 5000;
    private static final int MAX_REDIRECTS = 3;
    private static final int MAX_BYTES = 100 * 1024;
    private static final int MAX_URL = 500;
    private static final int MAX_TITLE = 120;
    private static final int MAX_SITE = 60;

    private static final Pattern URL_PATTERN = Pattern.compile(
            "https?://[^\\s<>\\[\\]\"']+", Pattern.CASE_INSENSITIVE);
    private static final Pattern META_PATTERN = Pattern.compile(
            "<meta\\b[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern ATTR_PATTERN = Pattern.compile(
            "([a-zA-Z_:][-a-zA-Z0-9_:.]*)\\s*=\\s*(\"[^\"]*\"|'[^']*'|[^\\s>]+)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TITLE_PATTERN = Pattern.compile(
            "<title\\b[^>]*>(.*?)</title>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern CHARSET_PATTERN = Pattern.compile(
            "charset\\s*=\\s*\"?([^;\\s\"]+)", Pattern.CASE_INSENSITIVE);

    private LinkPreviewFetcher() {
    }

    public static final class LinkPreview {
        private final String url;
        private final String title;
        private final String siteName;
        private final String imageUrl;

        private LinkPreview(String url, String title, String siteName, String imageUrl) {
            this.url = url;
            this.title = title;
            this.siteName = siteName;
            this.imageUrl = imageUrl;
        }

        public String getUrl() {
            return url;
        }

        public String getTitle() {
            return title;
        }

        public String getSiteName() {
            return siteName;
        }

        public String getImageUrl() {
            return imageUrl;
        }

        /** Null-safe parser for stored preview maps. */
        public static LinkPreview from(Object value) {
            if (!(value instanceof Map)) {
                return null;
            }
            Map<?, ?> data = (Map<?, ?>) value;
            Object url = data.get("url");
            Object title = data.get("title");
            Object siteName = data.get("siteName");
            Object imageUrl = data.get("imageUrl");
            if (!(url instanceof String) || !(title instanceof String)
                    || !(siteName instanceof String)) {
                return null;
            }
            return new LinkPreview((String) url, (String) title, (String) siteName,
                    imageUrl instanceof String ? (String) imageUrl : null);
        }

        public Map<String, Object> toMap() {
            Map<String, Object> data = new HashMap<>();
            data.put("url", url);
            data.put("title", title);
            data.put("siteName", siteName);
            if (imageUrl != null) {
                data.put("imageUrl", imageUrl);
            }
            return data;
        }
    }

    /** First public HTTPS URL in the text, or null. Trailing prose punctuation is ignored. */
    public static String extractFirstUrl(String text) {
        if (text == null) {
            return null;
        }
        Matcher matcher = URL_PATTERN.matcher(text);
        while (matcher.find()) {
            String candidate = stripTrailingPunctuation(matcher.group());
            if (isPublicHttps(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    /** Bounded HTTPS GET with manual redirects; returns null for any failure. */
    public static LinkPreview fetch(String text) {
        String original = extractFirstUrl(text);
        if (original == null) {
            return null;
        }
        HttpURLConnection connection = null;
        try {
            String current = original;
            for (int redirects = 0; redirects <= MAX_REDIRECTS; redirects++) {
                if (!isPublicHttps(current)) {
                    return null;
                }
                connection = (HttpURLConnection) new URL(current).openConnection();
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(TIMEOUT_MS);
                connection.setReadTimeout(TIMEOUT_MS);
                connection.setRequestMethod("GET");
                connection.setRequestProperty("Accept", "text/html,application/xhtml+xml");

                int status = connection.getResponseCode();
                if (status >= 300 && status < 400) {
                    String location = connection.getHeaderField("Location");
                    connection.disconnect();
                    connection = null;
                    if (location == null || redirects == MAX_REDIRECTS) {
                        return null;
                    }
                    current = new URL(new URL(current), location).toString();
                    continue;
                }
                if (status < 200 || status >= 300) {
                    return null;
                }
                String contentType = connection.getContentType();
                if (contentType == null
                        || !(contentType.toLowerCase(Locale.US).startsWith("text/html")
                             || contentType.toLowerCase(Locale.US).startsWith("application/xhtml+xml"))) {
                    return null;
                }
                byte[] bytes = readLimited(connection.getInputStream());
                String html = new String(bytes, charset(contentType));
                return parse(html, original);
            }
        } catch (Exception error) {
            LOG.warning("Link preview unavailable: " + error.getClass().getSimpleName());
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
        return null;
    }

    /** Pure parser so HTML samples can be tested without a network connection. */
    public static LinkPreview parse(String html, String pageUrl) {
        String title = null;
        String siteName = null;
        String image = null;
        if (html != null && META_PATTERN.matcher(html).find()) {
            Matcher metaTags = META_PATTERN.matcher(html);
            while (metaTags.find()) {
                Map<String, String> attrs = attributes(metaTags.group());
                String key = attrs.get("property");
                if (key == null) {
                    key = attrs.get("name");
                }
                if (key == null) {
                    continue;
                }
                String value = clean(attrs.get("content"));
                if (value.isEmpty()) {
                    continue;
                }
                switch (key.toLowerCase(Locale.US)) {
                    case "og:title":
                        if (title == null) {
                            title = value;
                        }
                        break;
                    case "og:site_name":
                        if (siteName == null) {
                            siteName = value;
                        }
                        break;
                    case "og:image":
                        if (image == null) {
                            image = value;
                        }
                        break;
                    default:
                        break;
                }
            }
        }
        if (title == null && html != null) {
            Matcher titleTag = TITLE_PATTERN.matcher(html);
            if (titleTag.find()) {
                title = clean(titleTag.group(1));
            }
        }
        if (title == null || title.isEmpty() || pageUrl == null || !isPublicHttps(pageUrl)) {
            return null;
        }
        String host = host(pageUrl);
        if (siteName == null || siteName.isEmpty()) {
            siteName = host;
        }
        String imageUrl = resolveImage(image, pageUrl);
        return new LinkPreview(pageUrl, truncate(title, MAX_TITLE), truncate(siteName, MAX_SITE),
                imageUrl);
    }

    private static Map<String, String> attributes(String tag) {
        Map<String, String> result = new HashMap<>();
        Matcher matcher = ATTR_PATTERN.matcher(tag);
        while (matcher.find()) {
            String value = matcher.group(2);
            if (value.length() >= 2 && (value.startsWith("\"") || value.startsWith("'"))) {
                value = value.substring(1, value.length() - 1);
            }
            result.put(matcher.group(1).toLowerCase(Locale.US), decode(value));
        }
        return result;
    }

    private static String resolveImage(String value, String pageUrl) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            String resolved = new URL(new URL(pageUrl), value).toString();
            if (!isPublicHttps(resolved) || resolved.length() > MAX_URL) {
                return null;
            }
            return resolved;
        } catch (Exception error) {
            return null;
        }
    }

    private static String clean(String value) {
        if (value == null) {
            return "";
        }
        return truncate(decode(value).replaceAll("\\s+", " ").trim(), MAX_TITLE);
    }

    private static String decode(String value) {
        return value.replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&#x27;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&nbsp;", " ");
    }

    private static String truncate(String value, int limit) {
        if (value == null) {
            return "";
        }
        return value.length() <= limit ? value : value.substring(0, limit).trim();
    }

    private static String stripTrailingPunctuation(String value) {
        int end = value.length();
        while (end > 0 && ".,;:!?)".indexOf(value.charAt(end - 1)) >= 0) {
            end--;
        }
        return value.substring(0, end);
    }

    private static byte[] readLimited(InputStream input) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int total = 0;
        while (total < MAX_BYTES) {
            int read = input.read(buffer, 0, Math.min(buffer.length, MAX_BYTES - total));
            if (read < 0) {
                break;
            }
            output.write(buffer, 0, read);
            total += read;
        }
        return output.toByteArray();
    }

    private static Charset charset(String contentType) {
        Matcher matcher = CHARSET_PATTERN.matcher(contentType);
        if (matcher.find()) {
            try {
                return Charset.forName(matcher.group(1));
            } catch (Exception ignored) {
                // Fall back to UTF-8.
            }
        }
        return StandardCharsets.UTF_8;
    }

    private static String host(String url) {
        try {
            return new URI(url).getHost();
        } catch (Exception error) {
            return "";
        }
    }

    private static boolean isPublicHttps(String value) {
        if (value == null || value.length() > MAX_URL) {
            return false;
        }
        try {
            URI uri = new URI(value);
            if (!"https".equalsIgnoreCase(uri.getScheme())) {
                return false;
            }
            String host = uri.getHost();
            if (host == null || host.isEmpty()) {
                return false;
            }
            host = host.toLowerCase(Locale.US);
            if (host.equals("localhost") || host.endsWith(".localhost")
                    || host.endsWith(".local") || host.endsWith(".internal")
                    || host.contains(":")) {
                return false;
            }
            if (host.matches("\\d+(\\.\\d+){3}")) {
                String[] parts = host.split("\\.");
                int first = Integer.parseInt(parts[0]);
                int second = Integer.parseInt(parts[1]);
                if (first == 0 || first == 10 || first >= 224
                        || first == 127 || (first == 169 && second == 254)
                        || (first == 172 && second >= 16 && second <= 31)
                        || (first == 192 && second == 168)) {
                    return false;
                }
            }
            return true;
        } catch (Exception error) {
            return false;
        }
    }
}
