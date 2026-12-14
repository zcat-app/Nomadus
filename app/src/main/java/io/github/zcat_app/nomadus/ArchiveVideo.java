package io.github.zcat_app.nomadus;

import android.text.Html;

import static io.github.zcat_app.nomadus.VideoFiles.resource;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Resolves only the selected Kiwix item, using the same two formats as the approved source check. */
final class ArchiveVideo {
    private static final int MAX_PAGE_REDIRECTS = 5;
    private static final Pattern MARKUP = Pattern.compile(
        "<!--[\\s\\S]*?(?:-->|$)|<(script|style|title|textarea|template)\\b(?:\"[^\"]*\"|'[^']*'|[^'\"<>]++)*+>"
        + "[\\s\\S]*?(?:</\\1\\s*>|$)|<(/?)([a-z][a-z0-9:-]*)\\b((?:\"[^\"]*\"|'[^']*'|[^'\"<>]++)*+)>",
        Pattern.CASE_INSENSITIVE);
    private static final Pattern ATTRIBUTE = Pattern.compile(
        "([^\\s=\"'<>/`]+)(?:\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'=<>`]+)))?");
    private static final Pattern REFRESH = Pattern.compile(
        "^\\s*0\\s*;\\s*url\\s*=\\s*['\"]?([^'\"]+?)['\"]?\\s*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern WATCH = Pattern.compile("^/watch/([a-z0-9_-]+)(?:\\?|$)", Pattern.CASE_INSENSITIVE);

    final List<URI> sources;
    final URI poster;
    final String title;
    final Details details;

    final List<VideoFiles.Track> tracks;

    private ArchiveVideo(List<URI> sources, URI poster, String title, Details details, List<VideoFiles.Track> tracks) {
        this.tracks = tracks;
        this.sources = sources;
        this.poster = poster;
        this.title = title;
        this.details = details;
    }

    static ArchiveVideo local(VideoFiles.Source item) {
        return new ArchiveVideo(Collections.singletonList(item.media), item.poster, item.title,
            new Details(item.creator, item.published, item.description, item.seconds, item.chapters, item.tracks.size()),
            item.tracks);
    }

    static final class Details {
        final String creator, published, description;
        final long runtimeSeconds;
        final int chapters, subtitleLanguages;

        Details(String creator, String published, String description, long runtimeSeconds,
                int chapters, int subtitleLanguages) {
            this.creator = creator;
            this.published = published;
            this.description = description;
            this.runtimeSeconds = runtimeSeconds;
            this.chapters = chapters;
            this.subtitleLanguages = subtitleLanguages;
        }
    }

    interface Read {
        String text(URI address) throws IOException;
    }

    /** A null descriptor means the item belongs in the article reader. Fetch failures remain retryable. */
    static ArchiveVideo resolve(URI archive, URI page, Read read) throws IOException, JSONException {
        page = resource(archive, archive, page.toString());
        if (page == null) throw new IOException("Page is outside its archive");
        String markup;
        for (int redirects = 0; ; redirects++) {
            try {
                markup = read.text(page);
                break;
            } catch (NomadLibrary.Redirect moved) {
                URI target = resource(archive, page, moved.location);
                if (target == null || redirects == MAX_PAGE_REDIRECTS) throw moved;
                page = target;
            } catch (NomadLibrary.ResponseTooLarge largePage) {
                // Let the article reader load a source page beyond the inspection limit.
                return null;
            }
        }
        Matcher tags = MARKUP.matcher(markup);
        boolean insideVideo = false;
        boolean foundVideo = false;
        String refresh = null;
        URI poster = null;
        List<URI> sources = new ArrayList<>();
        VideoFiles.Captions captions = new VideoFiles.Captions();
        while (tags.find()) {
            String name = tags.group(3);
            if (name == null) continue;
            boolean close = !tags.group(2).isEmpty();
            switch (name.toLowerCase(Locale.ROOT)) {
                case "video":
                    if (close) {
                        insideVideo = false;
                    } else if (!foundVideo) {
                        insideVideo = foundVideo = true;
                        Map<String, String> properties = attributes(tags.group(4));
                        addSource(sources, resource(archive, page, properties.get("src")));
                        poster = resource(archive, page, properties.get("poster"));
                    }
                    break;
                case "source":
                    if (insideVideo && !close) {
                        addSource(sources, resource(archive, page, attributes(tags.group(4)).get("src")));
                    }
                    break;
                case "track":
                    if (insideVideo && !close) {
                        Map<String, String> track = attributes(tags.group(4));
                        String kind = track.getOrDefault("kind", "subtitles");
                        String language = track.getOrDefault("srclang", "");
                        if ("subtitles".equalsIgnoreCase(kind) || "captions".equalsIgnoreCase(kind)) {
                            captions.add(track.getOrDefault("label", ""), language,
                                resource(archive, page, track.get("src")));
                        }
                    }
                    break;
                case "meta":
                    if (refresh == null && !close) {
                        Map<String, String> properties = attributes(tags.group(4));
                        if ("refresh".equalsIgnoreCase(properties.get("http-equiv"))) {
                            refresh = properties.get("content");
                        }
                    }
                    break;
                default:
                    break;
            }
        }
        if (foundVideo) return sources.isEmpty() ? null
            : new ArchiveVideo(sources, poster, "", htmlDetails(markup, captions.declared), captions.tracks);
        if (refresh == null) return null;
        Matcher redirect = REFRESH.matcher(refresh);
        URI target = redirect.matches() ? resource(archive, page, redirect.group(1)) : null;
        if (target == null || !archive.resolve("index.html").getRawPath().equals(target.getRawPath())
                || target.getRawFragment() == null) return null;
        Matcher watch = WATCH.matcher(target.getRawFragment());
        if (!watch.find()) return null;

        JSONObject metadata = new JSONObject(read.text(archive.resolve("videos/" + watch.group(1) + ".json")));
        URI source = resource(archive, archive, metadata.optString("videoPath"));
        if (source == null) throw new IOException("Video metadata has no playable path");
        return new ArchiveVideo(Collections.singletonList(source), resource(archive, archive, metadata.optString("thumbnailPath")),
            metadata.optString("title"), jsonDetails(archive, metadata, captions), captions.tracks);
    }

    private static Details jsonDetails(URI archive, JSONObject metadata, VideoFiles.Captions captions) {
        JSONArray subtitles = metadata.optJSONArray("subtitleList");
        String path = string(metadata, "subtitlePath");
        if (subtitles != null && subtitles.length() > 0) {
            for (int i = 0; i < subtitles.length(); i++) {
                String code = string(subtitles.optJSONObject(i), "code");
                captions.addSubtitle(archive, path, code, string(subtitles.optJSONObject(i), "name"));
            }
        }
        JSONArray chapters = metadata.optJSONArray("chapterList");
        return new Details(string(metadata.optJSONObject("author"), "channelTitle"),
            publicationDate(string(metadata, "publicationDate")), string(metadata, "description"),
            runtime(string(metadata, "duration")), chapters == null ? 0 : chapters.length(), captions.declared);
    }

    private static Details htmlDetails(String markup, int languages) {
        String creator = "", published = "", description = "", english = "";
        int descriptionsEnd = -1;
        Matcher tags = MARKUP.matcher(markup);
        while (tags.find()) {
            if (tags.group(3) == null || !tags.group(2).isEmpty()) continue;
            Map<String, String> properties = attributes(tags.group(4));
            String id = properties.get("id");
            if ("speaker".equals(id)) creator = elementText(markup, tags);
            else if ("date".equals(id)) published = elementText(markup, tags);
            else if ("descriptions".equals(id)) descriptionsEnd = elementEnd(markup, tags);
            else if (tags.start() < descriptionsEnd) {
                List<String> classes = Arrays.asList(properties.getOrDefault("class", "").split("\\s+"));
                if (description.isEmpty() && classes.contains("lang-default")) description = elementText(markup, tags);
                if (english.isEmpty() && classes.contains("lang-en")) english = elementText(markup, tags);
            }
        }
        return new Details(creator, published, description.isEmpty() ? english : description, 0, 0, languages);
    }

    private static int elementEnd(String markup, Matcher opening) {
        String name = opening.group(3);
        Matcher tags = MARKUP.matcher(markup).region(opening.end(), markup.length());
        int depth = 1;
        while (tags.find()) {
            if (!name.equalsIgnoreCase(tags.group(3))) continue;
            if (tags.group(2).isEmpty()) depth++;
            else if (--depth == 0) return tags.start();
        }
        return -1;
    }

    private static String elementText(String markup, Matcher opening) {
        int end = elementEnd(markup, opening);
        return end < 0 ? "" : Html.fromHtml(markup.substring(opening.end(), end),
            Html.FROM_HTML_MODE_COMPACT).toString().trim();
    }

    private static String string(JSONObject object, String key) {
        Object value = object == null ? null : object.opt(key);
        return value instanceof String ? ((String) value).trim() : "";
    }

    private static long runtime(String value) {
        try {
            return Math.max(0, Duration.parse(value).getSeconds());
        } catch (DateTimeParseException | ArithmeticException invalid) {
            return 0;
        }
    }

    private static String publicationDate(String value) {
        try {
            LocalDate date = value.length() == 10 ? LocalDate.parse(value)
                : Instant.parse(value).atOffset(ZoneOffset.UTC).toLocalDate();
            return date.format(DateTimeFormatter.ofPattern("d MMMM uuuu", ReaderText.locale()));
        } catch (java.time.DateTimeException invalid) {
            return "";
        }
    }

    private static void addSource(List<URI> sources, URI source) {
        if (source != null && !sources.contains(source)) sources.add(source);
    }

    private static Map<String, String> attributes(String tag) {
        Matcher matcher = ATTRIBUTE.matcher(tag);
        Map<String, String> properties = new LinkedHashMap<>();
        while (matcher.find()) {
            String value = matcher.group(2);
            if (value == null) value = matcher.group(3);
            if (value == null) value = matcher.group(4);
            if (value == null) value = "";
            if (value.indexOf('&') >= 0) {
                value = Html.fromHtml(value.replace("<", "&lt;"), Html.FROM_HTML_MODE_COMPACT).toString();
            }
            properties.putIfAbsent(matcher.group(1).toLowerCase(Locale.ROOT), value);
        }
        return properties;
    }
}
