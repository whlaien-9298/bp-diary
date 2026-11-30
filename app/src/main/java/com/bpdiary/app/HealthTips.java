package com.bpdiary.app;

import android.content.Context;
import android.text.Html;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Weekly health tips. The local rules always work offline; the optional WHO
 * fetch reads the public Chinese hypertension fact sheet and keeps a cache.
 */
public final class HealthTips {

    public static final String WHO_URL =
            "https://www.who.int/zh/news-room/fact-sheets/detail/hypertension";
    public static final String WHO_SOURCE = "世界卫生组织《高血压》实况报道";

    public static final class Tip {
        public final String text;
        public final String source;
        public final String url;
        public final boolean online;

        Tip(String text, String source, String url, boolean online) {
            this.text = text;
            this.source = source;
            this.url = url;
            this.online = online;
        }
    }

    private HealthTips() {
    }

    public static Tip localTip(Context context, ReadingRepository.Summary summary,
                               int aboveNormal, int count) {
        String text;
        if (count == 0) {
            text = context.getString(R.string.tip_no_data);
        } else if (aboveNormal > 0) {
            text = context.getString(R.string.tip_above, aboveNormal);
        } else if (summary.avgSystolic < 90 || summary.avgDiastolic < 60) {
            text = context.getString(R.string.tip_low);
        } else {
            text = context.getString(R.string.tip_normal);
        }
        return new Tip(text, context.getString(R.string.tip_local_source),
                "", false);
    }

    /** Blocking network call; call from a background executor only. */
    public static Tip fetchWhoTip() throws Exception {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(WHO_URL);
            connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(12000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("User-Agent",
                    "BPDiary/1.3 (Android; blood-pressure diary)");
            connection.setRequestProperty("Accept", "text/html");
            int code = connection.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                throw new java.io.IOException("HTTP " + code);
            }
            String html = readUtf8(connection.getInputStream(), 2 * 1024 * 1024);
            List<String> tips = extractTips(html);
            if (tips.isEmpty()) throw new java.io.IOException("No tip text");
            int index = Math.floorMod(LocalDate.now().getDayOfYear() / 7, tips.size());
            return new Tip(tips.get(index), WHO_SOURCE, WHO_URL, true);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static List<String> extractTips(String html) {
        String cleaned = html
                .replaceAll("(?is)<script.*?</script>", " ")
                .replaceAll("(?is)<style.*?</style>", " ")
                .replaceAll("(?is)<noscript.*?</noscript>", " ");
        Set<String> unique = new LinkedHashSet<>();
        Pattern pattern = Pattern.compile("(?is)<(p|li)[^>]*>(.*?)</\\1>");
        Matcher matcher = pattern.matcher(cleaned);
        while (matcher.find()) {
            String raw = matcher.group(2);
            String text = Html.fromHtml(raw, Html.FROM_HTML_MODE_LEGACY).toString();
            text = text.replace('\u00a0', ' ').replaceAll("\\s+", " ").trim();
            if (text.length() < 18 || text.length() > 180) continue;
            if (!text.contains("血压")) continue;
            if (text.startsWith("高血压是指") || text.contains("全世界估计")
                    || text.contains("患病率") || text.contains("重要事实")) {
                continue;
            }
            String lower = text.toLowerCase(Locale.SIMPLIFIED_CHINESE);
            if (!(lower.contains("盐") || lower.contains("运动") || lower.contains("体重")
                    || lower.contains("戒烟") || lower.contains("测量") || lower.contains("蔬菜")
                    || lower.contains("水果") || lower.contains("压力") || lower.contains("药物"))) {
                continue;
            }
            if (text.startsWith("世界卫生组织") || text.contains("版权所有")) continue;
            unique.add(text);
        }
        List<String> tips = new ArrayList<>(unique);
        tips.sort((a, b) -> Integer.compare(score(b), score(a)));
        return tips;
    }

    private static int score(String text) {
        int score = 0;
        if (text.contains("降低血压") || text.contains("预防")) score += 5;
        if (text.contains("盐")) score += 3;
        if (text.contains("运动") || text.contains("身体活动")) score += 3;
        if (text.contains("体重")) score += 2;
        if (text.contains("戒烟")) score += 2;
        if (text.contains("测量")) score += 1;
        if (text.contains("药物")) score += 1;
        return score;
    }

    private static String readUtf8(InputStream input, int maxBytes) throws Exception {
        try (InputStream in = input; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            int total = 0;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > maxBytes) throw new java.io.IOException("Response too large");
                out.write(buffer, 0, read);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    public static String formatFetchedAt(long millis) {
        if (millis <= 0) return "";
        java.time.LocalDateTime time = Formats.toLocal(millis);
        return time.format(java.time.format.DateTimeFormatter.ofPattern(
                "M月d日 HH:mm", Locale.SIMPLIFIED_CHINESE));
    }
}
