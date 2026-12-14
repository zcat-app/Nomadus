package io.github.zcat_app.nomadus;

import static io.github.zcat_app.nomadus.ReaderText.tr;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.VideoView;

import org.json.JSONException;

import java.io.IOException;
import java.io.File;
import java.nio.file.Files;
import java.net.URI;
import java.util.Collections;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Streams one library item and returns using the caller's existing article-result contract. */
public final class NativeVideoActivity extends ReaderActivity {
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    private static final int MEDIA_BACKGROUND = 0xff111111;
    private static final int POSTER_LIMIT = 4 * 1024 * 1024;
    private static final int STREAM_WAIT_MILLIS = 15_000;
    private static final int END_TOLERANCE_MILLIS = 2_000;

    private final ExecutorService reads = Executors.newSingleThreadExecutor();
    private Future<?> resolving;
    private final ExecutorService localReads = Executors.newSingleThreadExecutor();
    private final VideoFiles.PlaybackRequests requests = new VideoFiles.PlaybackRequests();
    private final ExecutorService measures = Executors.newSingleThreadExecutor();
    private VideoFiles files;
    private VideoFiles.Copy local;
    private VideoFiles.Plan plan;
    private VideoFiles.Cues cues;
    private int captions = -1;
    private TextView localStatus, cue;
    private Button cc;
    private DownloadViews.Progress progress;
    private boolean measured, confirmWhenReady, playWhenReady, restoreFull;
    private String format = "WebM";
    private ReaderTheme theme;
    private String server, archiveId, itemPath, collection, title;
    private boolean fromSavedVideos, bookmarked;
    private VideoBookmarks bookmarks;
    private VideoBookmarks.Entry bookmarkEntry;
    private URI base;
    private ArchiveVideo item;
    private FrameLayout root, slot, player;
    private LinearLayout mast, body, information;
    private boolean landscape;
    private int inlineScroll = -1;
    private ScrollView scroll;
    private TextView heading, sourceLabel, status, time, bookmarkStatus;
    private VideoInformationView videoInformation;
    private ImageButton play, mute, expand, bookmark, options;
    private SeekBar seek;
    private VideoView video;
    private ImageView posterView;
    private Bitmap poster;
    private MediaPlayer media;
    private int sourceIndex, position, duration, pendingSeek = -1;
    private boolean started, prepared, failed, muted, fullScreen, scrubbing, buffering;
    private boolean initialFocus = true;
    private boolean themeChanged, restoreThemeFocus;
    private int settingsScroll = -1;
    private LinearLayout.LayoutParams inlineMedia;

    static Intent intent(Context context, String server, URI base, String archiveId, String path, ReaderTheme theme,
                         String source, String title, boolean fromSavedVideos) {
        return new Intent(context, NativeVideoActivity.class)
            .putExtra("server", server).putExtra("base", base == null ? null : base.toString())
            .putExtra("archive-id", archiveId).putExtra("path", path).putExtra("theme", theme.label)
            .putExtra("source", source).putExtra("title", title).putExtra("from-saved-videos", fromSavedVideos);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        Intent args = getIntent();
        server = args.getStringExtra("server");
        archiveId = args.getStringExtra("archive-id");
        fromSavedVideos = args.getBooleanExtra("from-saved-videos", false);
        bookmarks = new VideoBookmarks(this);
        String address = state == null ? args.getStringExtra("base") : state.getString("base");
        NomadLibrary refreshed = ReaderSettingsActivity.refresh.peek(getTaskId(), URI.create(server));
        if (refreshed != null) address = refreshed.articleBase() == null ? null : refreshed.articleBase().toString();
        base = address == null ? null : URI.create(address);
        itemPath = args.getStringExtra("path");
        files = new VideoFiles(getNoBackupFilesDir(), server);
        local = files.find(archiveId, itemPath);
        collection = args.getStringExtra("source");
        title = args.getStringExtra("title");
        theme = ReaderTheme.fromLabel(state == null ? args.getStringExtra("theme") : state.getString("theme"));
        if (state != null) {
            position = state.getInt("position");
            captions = state.getInt("captions", -1);
            restoreFull = state.getBoolean("fullscreen");
            muted = state.getBoolean("muted");
            failed = state.getBoolean("failed");
            restoreThemeFocus = state.getBoolean("theme-focus");
            settingsScroll = state.getInt("settings-scroll", -1);
            initialFocus = !restoreThemeFocus;
        }
        draw();
        if (state != null) {
            videoInformation.restoreDisclosures(state.getBoolean("video-details-open"),
                state.getBoolean("video-description-open"));
        }
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::onBackPressed);
        }
    }

    @Override protected void onStart() {
        super.onStart();
        started = true;
        if (local == null) {
            local = files.find(archiveId, itemPath);
            if (local != null) adoptLocalCopy();
        }
        if (refreshTransfer()) return;
        if (failed) showFailure();
        else if (item == null) resolve();
        else openMedia();
        initialFocus = false;
    }

    @Override protected void onPause() {
        if (prepared && video.isPlaying()) {
            video.pause();
            updatePlay(false);
        }
        keepPosition();
        super.onPause();
    }

    @Override protected void onStop() {
        started = false;
        if (resolving != null) {
            resolving.cancel(true);
            resolving = null;
        }
        releaseMedia();
        super.onStop();
    }

    @Override protected void onDestroy() {
        reads.shutdownNow();
        localReads.shutdownNow();
        measures.shutdownNow();
        super.onDestroy();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        keepPosition();
        state.putInt("position", position);
        state.putInt("captions", captions);
        state.putBoolean("fullscreen", fullScreen || restoreFull);
        state.putString("base", base == null ? null : base.toString());
        state.putBoolean("muted", muted);
        state.putBoolean("failed", failed);
        state.putString("theme", theme.label);
        state.putBoolean("theme-focus", themeChanged || restoreThemeFocus);
        state.putInt("settings-scroll", settingsScroll);
        state.putBoolean("video-details-open", videoInformation.detailsExpanded());
        state.putBoolean("video-description-open", videoInformation.descriptionExpanded());
    }

    @Override public void onBackPressed() {
        if (fullScreen) toggleFullscreen();
        else finish();
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) restoreOptionsWhenReady();
    }

    private void restoreOptionsWhenReady() {
        if (!restoreThemeFocus || !hasWindowFocus() || (!prepared && !failed)) return;
        restoreThemeFocus = false;
        focusOptions(options);
        // The description and expanded details are populated asynchronously. Wait for
        // their layout or ScrollView will clamp the old offset to the loading screen.
        if (settingsScroll >= 0) {
            scroll.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
                @Override public boolean onPreDraw() {
                    scroll.getViewTreeObserver().removeOnPreDrawListener(this);
                    scroll.scrollTo(0, settingsScroll);
                    settingsScroll = -1;
                    return true;
                }
            });
            scroll.invalidate();
        }
    }

    private void resolve() {
        int request = requests.beginOpening();
        showOpening();
        final View opening = status;
        if (local != null) {
            item = ArchiveVideo.local(local.source);
            title = local.source.title;
            collection = local.source.collection;
            heading.setText(title);
            readBookmark();
            videoInformation.bind(collection, title, item.details);
            showVideoInformation(true);
            openMedia();
            ArchiveVideo found = item;
            if (found.poster != null) localReads.execute(() -> readPoster(found, opening));
            return;
        }
        resolving = reads.submit(() -> {
            try {
                String archivePath = NativeArticleActivity.archivePath(itemPath);
                if (archivePath == null) throw new IOException("Missing archive path");
                URI service = base;
                if (service == null) service = NomadLibrary.kiwixService(URI.create(server));
                if (service == null) throw new IOException("Kiwix service is unavailable");
                URI archive = NomadAddress.endpoint(service, archivePath + "/");
                URI page = NomadAddress.endpoint(service, itemPath);
                ArchiveVideo found = ArchiveVideo.resolve(archive, page, NomadLibrary::text);
                URI connected = service;
                runOnUiThread(() -> {
                    if (!started || !requests.currentOpening(request) || opening != status || isFinishing()) return;
                    resolving = null;
                    base = connected;
                    if (found == null) {
                        if (fromSavedVideos) {
                            showFailure();
                            return;
                        }
                        Intent article = NativeArticleActivity.intent(this, null, base, itemPath, theme, collection, title)
                            .putExtra(NativeArticleActivity.LIBRARY, server);
                        startActivity(article.addFlags(Intent.FLAG_ACTIVITY_FORWARD_RESULT));
                        finish();
                        return;
                    }
                    item = found;
                    if (!found.title.isEmpty()) title = found.title;
                    heading.setText(title);
                    readBookmark();
                    videoInformation.bind(collection, title, found.details);
                    showVideoInformation(true);
                    openMedia();
                });
                if (found != null && found.poster != null) readPoster(found, opening);
            } catch (IOException | JSONException | IllegalArgumentException unavailable) {
                runOnUiThread(() -> {
                    if (started && requests.currentOpening(request) && opening == status && !isFinishing()) {
                        resolving = null;
                        showFailure();
                    }
                });
            }
        });
    }

    private void readPoster(ArchiveVideo found, View opening) {
        try {
            byte[] data = "file".equals(found.poster.getScheme()) ? Files.readAllBytes(new File(found.poster).toPath())
                : NomadLibrary.read(found.poster, null, POSTER_LIMIT);
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, options);
            options.inSampleSize = 1;
            while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 1440)
                options.inSampleSize *= 2;
            options.inJustDecodeBounds = false;
            Bitmap bitmap = BitmapFactory.decodeByteArray(data, 0, data.length, options);
            runOnUiThread(() -> {
                if (!started || item != found || opening != status) return;
                poster = bitmap;
                if (posterView != null) posterView.setImageBitmap(bitmap);
            });
        } catch (IOException ignored) {
            // The thumbnail can disappear independently of the stream.
        }
    }

    private void openMedia() {
        View focused = getCurrentFocus();
        boolean focusMedia = focused == null || focused == status || focused == play;
        if (fullScreen) {
            toggleFullscreen();
            restoreFull = true;
        }
        releaseMedia();
        duration = 0;
        // Leave the loading control attached until the player has a focusable control.
        View opening = status != null && status.getParent() == slot ? status : null;
        if (player != null) slot.removeView(player);
        player = new FrameLayout(this);
        player.setBackground(shape(MEDIA_BACKGROUND, 6));
        player.setClipToOutline(true);
        slot.addView(player, MATCH, MATCH);
        VideoView stream = new VideoView(this);
        stream.setFocusable(false);
        stream.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        video = stream;
        player.addView(stream, new FrameLayout.LayoutParams(MATCH, MATCH, Gravity.CENTER));
        posterView = new ImageView(this);
        posterView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        posterView.setImageBitmap(poster);
        posterView.setBackgroundColor(MEDIA_BACKGROUND);
        posterView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        player.addView(posterView, MATCH, MATCH);
        addControls();

        stream.setOnPreparedListener(current -> {
            if (stream != video) return;
            media = current;
            prepared = true;
            buffering = false;
            streamReady();
            duration = Math.max(0, current.getDuration());
            videoInformation.updateDuration(duration);
            measureDownload();
            if (captions >= 0 && cues == null) loadCaptions(captions);
            seek.setMax(Math.max(1, duration));
            seek.setEnabled(duration > 0);
            play.setEnabled(true);
            applyVolume();
            current.setOnSeekCompleteListener(done -> {
                if (stream != video) return;
                pendingSeek = -1;
                streamReady();
                position = video.getCurrentPosition();
                tick.run();
            });
            if (position > 0 && duration > 0) seekTo(Math.min(position, duration));
            if (restoreFull && !fullScreen) {
                restoreFull = false;
                toggleFullscreen();
            }
            if (playWhenReady) {
                playWhenReady = false;
                video.start();
                updatePlay(true);
            }
            tick.run();
            if (focusMedia && (getCurrentFocus() == null || getCurrentFocus() == opening)) focusPlayer(play);
            if (opening != null) slot.removeView(opening);
            restoreOptionsWhenReady();
        });
        stream.setOnInfoListener((current, what, extra) -> {
            if (stream != video) return false;
            if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                posterView.setVisibility(View.GONE);
            } else if (what == MediaPlayer.MEDIA_INFO_BUFFERING_START && !buffering) {
                buffering = true;
                waitForStream();
            } else if (what == MediaPlayer.MEDIA_INFO_BUFFERING_END) {
                buffering = false;
                streamReady();
            }
            return false;
        });
        stream.setOnCompletionListener(current -> {
            if (stream != video) return;
            // A truncated HTTP response can look like EOF to the decoder.
            if (duration - position > END_TOLERANCE_MILLIS) {
                showFailure();
                return;
            }
            position = duration;
            pendingSeek = -1;
            buffering = false;
            streamReady();
            updatePlay(false);
            updateTime();
        });
        stream.setOnErrorListener((current, what, extra) -> {
            if (stream == video) mediaUnavailable();
            return true;
        });
        waitForStream();
        if (local != null) stream.setVideoURI(Uri.fromFile(new File(local.source.media)));
        else stream.setVideoURI(Uri.parse(item.sources.get(sourceIndex).toString()),
            Collections.singletonMap("android-allow-cross-domain-redirect", "0"));
    }

    private void addControls() {
        cue = label("", 16, Color.WHITE);
        cue.setBackgroundColor(0xd9000000);
        cue.setGravity(Gravity.CENTER);
        cue.setPadding(dp(4), dp(2), dp(4), dp(2));
        cue.setLineSpacing(0, 1.15f);
        cue.setVisibility(View.GONE);
        FrameLayout.LayoutParams cuePosition = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        cuePosition.setMargins(dp(10), 0, dp(10), dp(78));
        player.addView(cue, cuePosition);
        LinearLayout controls = column();
        controls.setPadding(dp(6), dp(12), dp(6), dp(1));
        controls.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{Color.TRANSPARENT, 0xe7000000}));
        player.addView(controls, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM));

        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        controls.addView(actions, MATCH, WRAP);
        play = mediaControl(android.R.drawable.ic_media_play, ReaderText.format("Play %1$s", title));
        play.setEnabled(false);
        actions.addView(play, dp(44), dp(42));
        play.setOnClickListener(v -> {
            if (video.isPlaying()) {
                video.pause();
                updatePlay(false);
            } else {
                if (position >= duration && duration > 0) seekTo(0);
                video.start();
                updatePlay(true);
                tick.run();
            }
        });
        time = label("", getResources().getConfiguration().screenWidthDp <= 360 ? 12 : 14, Color.WHITE);
        time.setAutoSizeTextTypeUniformWithConfiguration(9, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        time.setMaxLines(1);
        time.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        actions.addView(time, new LinearLayout.LayoutParams(0, WRAP, 1));
        mute = mediaControl(volumeIcon(), muted ? tr("Unmute") : tr("Mute"));
        actions.addView(mute, dp(44), dp(42));
        mute.setOnClickListener(v -> {
            muted = !muted;
            mute.setImageResource(volumeIcon());
            mute.setContentDescription(muted ? tr("Unmute") : tr("Mute"));
            applyVolume();
        });
        cc = new Button(this, null, android.R.attr.borderlessButtonStyle);
        cc.setText("CC");
        cc.setTextColor(Color.WHITE);
        cc.setTextSize(17);
        cc.setPadding(0, 0, 0, 0);
        cc.setAutoSizeTextTypeUniformWithConfiguration(10, 17, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        cc.setContentDescription(tr("Captions"));
        cc.setVisibility(item.tracks.isEmpty() ? View.GONE : View.VISIBLE);
        cc.setOnClickListener(v -> chooseCaptions());
        actions.addView(cc, dp(46), dp(46));
        expand = mediaControl(R.drawable.video_fullscreen, tr("Fullscreen"));
        actions.addView(expand, dp(44), dp(42));
        expand.setOnClickListener(v -> toggleFullscreen());

        seek = new SeekBar(this);
        seek.setEnabled(false);
        seek.setContentDescription(tr("Playback position"));
        seek.setProgressTintList(ColorStateList.valueOf(Color.WHITE));
        GradientDrawable thumb = shape(Color.WHITE, 5);
        thumb.setSize(dp(10), dp(10));
        seek.setThumb(thumb);
        seek.setProgressBackgroundTintList(ColorStateList.valueOf(0x99ffffff));
        controls.addView(seek, MATCH, dp(26));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser || !prepared) return;
                if (scrubbing) time.setText(timestamp(progress) + " / " + timestamp(duration));
                else seekTo(progress);
            }

            @Override public void onStartTrackingTouch(SeekBar bar) {
                scrubbing = true;
            }

            @Override public void onStopTrackingTouch(SeekBar bar) {
                scrubbing = false;
                if (prepared) seekTo(bar.getProgress());
            }
        });
        updateTime();
    }

    private void seekTo(int target) {
        pendingSeek = target;
        position = target;
        waitForStream();
        if (target > 0 && posterView != null) posterView.setVisibility(View.GONE);
        try {
            media.seekTo(target, MediaPlayer.SEEK_CLOSEST);
            updateTime();
        } catch (IllegalStateException unavailable) {
            showFailure();
        }
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!started || !prepared || video == null) return;
            player.removeCallbacks(this);
            keepPosition();
            if (!scrubbing) updateTime();
            if (pendingSeek >= 0 || video.isPlaying()) player.postDelayed(this, cues == null ? 250 : 100);
        }
    };

    private void keepPosition() {
        if (prepared && pendingSeek < 0 && video != null) position = video.getCurrentPosition();
    }

    private void updateTime() {
        updateCue(position);
        time.setText(timestamp(position) + " / " + timestamp(duration));
        seek.setProgress(position);
        if (Build.VERSION.SDK_INT >= 30 && duration > 0)
            seek.setStateDescription(ReaderText.format("%1$s of %2$s", timestamp(position), timestamp(duration)));
    }

    private static String timestamp(int milliseconds) {
        int seconds = milliseconds / 1000;
        if (seconds >= 3600) return String.format(ReaderText.locale(), "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
        return String.format(ReaderText.locale(), "%d:%02d", seconds / 60, seconds % 60);
    }

    private void updatePlay(boolean playing) {
        play.setImageResource(playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play);
        play.setContentDescription(ReaderText.format(playing ? "Pause %1$s" : "Play %1$s", title));
    }

    private int volumeIcon() {
        return muted ? android.R.drawable.ic_lock_silent_mode : android.R.drawable.ic_lock_silent_mode_off;
    }

    private void applyVolume() {
        if (media == null) return;
        float volume = muted ? 0f : 1f;
        media.setVolume(volume, volume);
    }

    private final Runnable streamTimedOut = this::mediaUnavailable;

    private void mediaUnavailable() {
        if (!prepared && sourceIndex + 1 < item.sources.size()) {
            sourceIndex++;
            openMedia();
        } else {
            showFailure();
        }
    }

    // MediaPlayer may keep reconnecting after a cut stream without delivering an error.
    private void waitForStream() {
        player.removeCallbacks(streamTimedOut);
        player.postDelayed(streamTimedOut, STREAM_WAIT_MILLIS);
    }

    private void streamReady() {
        if (prepared && !buffering && pendingSeek < 0) player.removeCallbacks(streamTimedOut);
    }

    private void releaseMedia() {
        if (player != null) {
            player.removeCallbacks(tick);
            player.removeCallbacks(streamTimedOut);
        }
        VideoView previous = video;
        video = null;
        media = null;
        pendingSeek = -1;
        prepared = false;
        scrubbing = false;
        buffering = false;
        if (previous != null) previous.stopPlayback();
    }

    private void showVideoInformation(boolean visible) {
        sourceLabel.setVisibility(visible ? View.GONE : View.VISIBLE);
        videoInformation.setVisibility(visible ? View.VISIBLE : View.GONE);
        LinearLayout.LayoutParams titleSize = (LinearLayout.LayoutParams) heading.getLayoutParams();
        titleSize.topMargin = visible ? 0 : dp(12);
        heading.setLayoutParams(titleSize);
    }

    private void showOpening() {
        showVideoInformation(false);
        View current = getCurrentFocus();
        boolean moveFocus = initialFocus || current == null
            || (status != null && current.getParent() == status.getParent());
        slot.removeAllViews();
        slot.setLayoutParams(inlineMedia);
        status = label(tr("Opening video…"), 16, theme.muted);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        slot.addView(status, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER));
        if (moveFocus) focusPlayer(status);
    }

    private void showFailure() {
        View focused = getCurrentFocus();
        boolean playerFocused = initialFocus || focused == null || focused == status
            || focused == play || focused == seek || focused == mute || focused == expand;
        failed = true;
        if (fullScreen) toggleFullscreen();
        releaseMedia();
        slot.removeAllViews();
        LinearLayout.LayoutParams recoverySize = new LinearLayout.LayoutParams(inlineMedia);
        recoverySize.height = WRAP;
        slot.setLayoutParams(recoverySize);
        LinearLayout recovery = column();
        recovery.setGravity(Gravity.CENTER_VERTICAL);
        recovery.setPadding(0, dp(8), 0, dp(8));
        status = label(tr("Video unavailable. Check your connection to NOMAD."), 16, theme.error);
        status.setLetterSpacing(0.018f);
        status.setLineSpacing(0, 1.15f);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        recovery.addView(status, MATCH, WRAP);
        Button retry = button(tr("Try again"), theme.ink, theme.field);
        retry.setTypeface(Typeface.DEFAULT_BOLD);
        retry.setPaddingRelative(dp(12), 0, dp(12), 0);
        retry.setBackground(buttonBackground(theme.ink, theme.field, true));
        retry.setOnClickListener(v -> {
            failed = false;
            sourceIndex = 0;
            item = null;
            resolve();
        });
        LinearLayout.LayoutParams retrySize = new LinearLayout.LayoutParams(WRAP, WRAP);
        retrySize.topMargin = dp(16);
        recovery.addView(retry, retrySize);
        slot.addView(recovery, MATCH, WRAP);
        if (playerFocused) focusPlayer(retry);
        restoreOptionsWhenReady();
    }

    private void focusPlayer(View control) {
        control.setFocusable(true);
        if (!control.isInTouchMode()) control.requestFocus();
    }

    private void padBody() {
        int side = fullScreen ? 0 : dp(16);
        body.setPadding(side, fullScreen ? 0 : dp(landscape ? 7 : 12),
            side, fullScreen ? 0 : dp(landscape ? 6 : 20));
    }

    /** Measure the wrapped heading and disclosure before assigning the remaining
     * space to the same playing surface. Very long text scrolls naturally. */
    private final class LandscapeScroll extends ScrollView {
        private boolean expanded;

        LandscapeScroll() { super(NativeVideoActivity.this); }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            // Use the inset-adjusted viewport, even when screenWidthDp includes the bars.
            if (!fullScreen && MeasureSpec.getMode(widthSpec) == MeasureSpec.EXACTLY) {
                int width = Math.min(dp(768), MeasureSpec.getSize(widthSpec));
                if (body.getLayoutParams().width != width) {
                    body.getLayoutParams().width = width;
                    body.forceLayout();
                }
            }
            super.onMeasure(widthSpec, heightSpec);
            if (failed || getMeasuredHeight() == 0) return;
            int height = getMeasuredHeight();
            if (!fullScreen) {
                int remaining = height - (body.getMeasuredHeight() - slot.getMeasuredHeight());
                if (videoInformation.detailsExpanded()) {
                    remaining += information.getMeasuredHeight() + body.getPaddingTop() + inlineMedia.topMargin;
                    height = Math.max(dp(206), Math.min(dp(210), remaining));
                } else {
                    height = Math.max(dp(206), Math.min(dp(236), remaining));
                }
            }
            if (slot.getLayoutParams().height != height) {
                slot.getLayoutParams().height = height;
                slot.forceLayout();
                body.forceLayout();
                super.onMeasure(widthSpec, heightSpec);
            }
        }

        @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            super.onLayout(changed, left, top, right, bottom);
            if (fullScreen || videoInformation.getVisibility() != VISIBLE) return;
            boolean open = videoInformation.detailsExpanded();
            if (inlineScroll >= 0) {
                scrollTo(0, inlineScroll);
                inlineScroll = -1;
            } else if (expanded != open) {
                scrollTo(0, open ? slot.getTop() : 0);
            }
            expanded = open;
        }
    }

    private void draw() {
        root = new FrameLayout(this);
        root.setBackgroundColor(theme.paper);
        LinearLayout screen = column();
        screen.setBackgroundColor(theme.paper);
        root.addView(screen, MATCH, MATCH);
        mast = videosToolbar();
        screen.addView(mast, MATCH, WRAP);
        Configuration metrics = getResources().getConfiguration();
        landscape = metrics.orientation == Configuration.ORIENTATION_LANDSCAPE && metrics.screenHeightDp <= 480;
        scroll = landscape ? new LandscapeScroll() : new ScrollView(this);
        scroll.setFocusable(false);
        screen.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1));
        body = column();
        padBody();
        int maxWidth = Math.min(getResources().getConfiguration().screenWidthDp, 768);
        scroll.addView(body, new FrameLayout.LayoutParams(dp(maxWidth), WRAP, Gravity.TOP | Gravity.CENTER_HORIZONTAL));

        slot = new FrameLayout(this);
        information = column();
        sourceLabel = label(collection, 14, theme.muted);
        information.addView(sourceLabel, MATCH, WRAP);
        heading = label(title, 24, theme.ink);
        heading.setTextScaleX(0.98f);
        heading.setTypeface(Typeface.create(theme.titleFont, Typeface.NORMAL));
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        LinearLayout.LayoutParams titleSize = new LinearLayout.LayoutParams(MATCH, WRAP);
        titleSize.topMargin = dp(12);
        information.addView(heading, titleSize);

        if (landscape) {
            heading.setTextSize(21);
            heading.setIncludeFontPadding(false);
            body.addView(information, MATCH, WRAP);
            LinearLayout.LayoutParams mediaSize = new LinearLayout.LayoutParams(MATCH, dp(236));
            mediaSize.topMargin = dp(7);
            body.addView(slot, mediaSize);
        } else {
            int height = Math.min((maxWidth - 32) * 9 / 16, metrics.screenHeightDp * 65 / 100);
            LinearLayout.LayoutParams mediaSize = new LinearLayout.LayoutParams(MATCH, dp(height));
            mediaSize.topMargin = dp(10);
            body.addView(slot, mediaSize);
            LinearLayout.LayoutParams details = new LinearLayout.LayoutParams(MATCH, WRAP);
            details.topMargin = dp(13);
            body.addView(information, details);
        }
        progress = new DownloadViews.Progress(this, theme);
        LinearLayout.LayoutParams progressSize = new LinearLayout.LayoutParams(MATCH, WRAP);
        progressSize.topMargin = dp(12);
        body.addView(progress, progressSize);
        videoInformation = new VideoInformationView(this, theme, landscape);
        LinearLayout.LayoutParams informationSize = new LinearLayout.LayoutParams(MATCH, WRAP);
        informationSize.topMargin = dp(landscape ? 6 : 12);
        body.addView(videoInformation, informationSize);
        bookmarkStatus = label("", 16, theme.action);
        bookmarkStatus.setVisibility(View.GONE);
        bookmarkStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout.LayoutParams messageSize = new LinearLayout.LayoutParams(MATCH, WRAP);
        messageSize.topMargin = dp(8);
        body.addView(bookmarkStatus, messageSize);
        inlineMedia = (LinearLayout.LayoutParams) slot.getLayoutParams();
        setContentView(root);
        installInsets();
    }

    private LinearLayout videosToolbar() {
        LinearLayout header = column();
        header.setBackgroundColor(theme.mast);
        LinearLayout row = new LinearLayout(this);
        row.setMinimumHeight(dp(64));
        row.setPadding(dp(8), 0, dp(8), 0);
        row.setGravity(Gravity.CENTER_VERTICAL);
        ImageButton back = toolbarAction(R.drawable.article_back,
            getIntent().getBooleanExtra("from-downloads", false) ? tr("Back to Downloads")
                : getIntent().getBooleanExtra("from-home-saved", false) ? tr("Back to Saved")
                : fromSavedVideos ? tr("Back to Saved videos") : tr("Back to results"), v -> onBackPressed());
        row.addView(back, dp(48), dp(48));
        TextView section = label(tr("Videos"), 24, theme.brand);
        section.setTypeface(Typeface.create(theme.titleFont, Typeface.NORMAL));
        if (Build.VERSION.SDK_INT >= 28) section.setAccessibilityHeading(true);
        LinearLayout labels = column();
        labels.addView(section, MATCH, WRAP);
        localStatus = label(tr("On this phone"), 14, theme.brand);
        localStatus.setVisibility(local == null ? View.GONE : View.VISIBLE);
        labels.addView(localStatus, MATCH, WRAP);
        row.addView(labels, new LinearLayout.LayoutParams(0, WRAP, 1));
        bookmark = toolbarAction(R.drawable.bookmark_outline, tr("Bookmark video"), v -> toggleBookmark());
        bookmark.setVisibility(View.INVISIBLE);
        row.addView(bookmark, dp(48), dp(48));
        options = toolbarAction(R.drawable.article_overflow, tr("More options"), this::showMenu);
        row.addView(options, dp(48), dp(48));
        header.addView(row, MATCH, WRAP);
        if (theme == ReaderTheme.DAYLIGHT) {
            View rule = new View(this);
            rule.setBackgroundColor(0xffadbed0);
            header.addView(rule, MATCH, dp(1));
        }
        return header;
    }

    private ImageButton toolbarAction(int icon, String description, View.OnClickListener action) {
        ImageButton button = new ImageButton(this);
        button.setImageResource(icon);
        button.setImageTintList(ColorStateList.valueOf(theme.brand));
        button.setBackground(buttonBackground(theme.brand, theme.mast, false));
        button.setContentDescription(description);
        button.setOnClickListener(action);
        return button;
    }

    private void readBookmark() {
        if (archiveId == null || archiveId.isEmpty()) return;
        bookmarkEntry = new VideoBookmarks.Entry(archiveId, itemPath, title, collection);
        try {
            String key = bookmarkEntry.key();
            bookmarked = bookmarks.list(server).stream().anyMatch(entry -> entry.key().equals(key));
        } catch (IOException unreadable) {
            showBookmarkStatus(tr("Couldn’t read Saved videos. Try again."), true);
        }
        updateBookmark();
    }

    private void toggleBookmark() {
        if (bookmarkEntry == null) return;
        if (bookmarked) {
            VideoBookmarks.Entry entry = bookmarkEntry;
            boolean copyKept = files.find(entry.archiveId, entry.path) != null;
            BookmarkRemoval.confirm(this, theme, bookmark, entry.title + " · " + entry.source, copyKept, () -> {
                try {
                    VideoBookmarks.Removal removed = bookmarks.remove(server, Collections.singleton(entry.key()));
                    bookmarked = false;
                    updateBookmark();
                    bookmarkStatus.setVisibility(View.GONE);
                    BookmarkRemoval.undo(this, theme, copyKept, () -> {
                        bookmarks.undo(server, removed);
                        readBookmark();
                    });
                } catch (IOException failure) {
                    showBookmarkStatus(tr("Couldn’t update Saved videos. Try again."), true);
                }
            });
            return;
        }
        try {
            bookmarks.save(server, bookmarkEntry);
            bookmarked = true;
            BookmarkRemoval.clear(this);
            updateBookmark();
            showBookmarkStatus(tr("Added to Saved videos"), false);
        } catch (IOException failure) {
            showBookmarkStatus(tr("Couldn’t update Saved videos. Try again."), true);
        }
    }

    private void updateBookmark() {
        bookmark.setImageResource(bookmarked ? R.drawable.bookmark_filled : R.drawable.bookmark_outline);
        bookmark.setContentDescription(bookmarked ? tr("Remove bookmark") : tr("Bookmark video"));
        if (Build.VERSION.SDK_INT >= 30) bookmark.setStateDescription(bookmarked ? tr("Bookmarked") : null);
        bookmark.setVisibility(View.VISIBLE);
    }

    private void showBookmarkStatus(String message, boolean error) {
        bookmarkStatus.setTextColor(error ? theme.error : theme.action);
        bookmarkStatus.setText(message);
        bookmarkStatus.setVisibility(View.VISIBLE);
        if (error) android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_SHORT).show();
    }

    private void showMenu(View anchor) {
        int style = theme == ReaderTheme.NIGHT ? android.R.style.Theme_Material : android.R.style.Theme_Material_Light;
        PopupMenu menu = new PopupMenu(new ContextThemeWrapper(this, style), anchor);
        VideoFiles.Job job = currentDownload();
        if (local != null) menu.getMenu().add(0, 2, 0, tr("Remove download"));
        else if (job != null && job.phase == VideoFiles.Phase.BUSY)
            menu.getMenu().add(0, 3, 0, tr("Cancel download"));
        else if (prepared) menu.getMenu().add(0, 4, 0, tr("Download for offline watching"));
        menu.getMenu().add(0, 1, 1, tr("Settings"));
        boolean[] themeChosen = {false};
        menu.setOnMenuItemClickListener(choice -> {
            if (choice.getItemId() == 2) { removeCopy(); return true; }
            if (choice.getItemId() == 3) { job.cancel(); refreshTransfer(); return true; }
            if (choice.getItemId() == 4) { confirmDownload(); return true; }
            themeChosen[0] = true;
            settingsScroll = scroll.getScrollY();
            ReaderSettingsActivity.open(this, "Video");
            return true;
        });
        menu.setOnDismissListener(ignored -> {
            if (!themeChosen[0] && !anchor.isInTouchMode()) focusOptions(anchor);
        });
        menu.show();
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != ReaderSettingsActivity.REQUEST) return;
        theme = ReaderTheme.fromLabel(getSharedPreferences("reader", MODE_PRIVATE).getString("theme", theme.label));
        themeChanged = true;
        recreate();
    }

    private void focusOptions(View anchor) {
        anchor.post(() -> {
            if (!anchor.isAttachedToWindow()) return;
            if (getSystemService(AccessibilityManager.class).isTouchExplorationEnabled())
                anchor.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
            else anchor.requestFocusFromTouch();
        });
    }

    private static void validate(File video, File poster) throws IOException {
        android.media.MediaMetadataRetriever metadata = new android.media.MediaMetadataRetriever();
        try {
            metadata.setDataSource(video.getAbsolutePath());
            if (!"yes".equals(metadata.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO))
                    || Long.parseLong(metadata.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)) <= 0)
                throw new IOException("Incomplete video");
        } finally { metadata.release(); }
        if (poster != null) {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(poster.getAbsolutePath(), options);
            if (options.outWidth < 1 || options.outHeight < 1) throw new IOException("Invalid poster");
        }
    }

    private void measureDownload() {
        if (local != null) {
            format = local.source.format;
            videoInformation.updateFile(format, local.bytes, item.tracks.size());
            return;
        }
        if (item.details.subtitleLanguages != item.tracks.size()) return;
        URI url = item.sources.get(sourceIndex);
        if (plan != null && url.equals(plan.source.media)) return;
        format = url.getPath().toLowerCase(Locale.ROOT).endsWith(".webm") ? "WebM" :
            url.getPath().toLowerCase(Locale.ROOT).endsWith(".mp4") ? "MP4" : tr("Video");
        ArchiveVideo.Details info = item.details;
        VideoFiles.Source source = new VideoFiles.Source(archiveId, itemPath, title, collection, info.creator,
            info.published, info.description, info.chapters, duration / 1000, url, item.poster, item.tracks);
        VideoFiles.Plan checking = plan = new VideoFiles.Plan(source, new VideoFiles.Network());
        measured = false;
        measures.execute(() -> {
            try {
                checking.measure();
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
                return;
            } catch (IOException unavailable) {
                checking.bytes = -1;
            }
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing() || plan != checking) return;
                measured = true;
                videoInformation.updateFile(format, checking.bytes, checking.source.tracks.size());
                if (confirmWhenReady && started) confirmDownload();
            });
        });
    }

    private VideoFiles.Job currentDownload() {
        VideoFiles.Job job = files.active();
        return job != null && job.plan.source.archive.equals(archiveId) && job.plan.source.path.equals(itemPath)
            ? job : null;
    }

    private void adoptLocalCopy() {
        keepPosition();
        playWhenReady = prepared && video.isPlaying();
        if (resolving != null) {
            resolving.cancel(true);
            resolving = null;
        }
        item = null;
        sourceIndex = 0;
        cues = null;
        failed = measured = confirmWhenReady = false;
        plan = null;
    }

    /** True when this call has already started opening the newly published copy. */
    private boolean refreshTransfer() {
        if (isFinishing() || isDestroyed()) return false;
        VideoFiles.Job job = currentDownload();
        progress.bind(job, this::refreshTransfer);
        boolean published = false;
        if (local == null && job != null && job.phase == VideoFiles.Phase.COMPLETE) {
            local = files.find(archiveId, itemPath);
            published = local != null;
            if (published) adoptLocalCopy();
        }
        localStatus.setVisibility(local == null ? View.GONE : View.VISIBLE);
        if (!published || !started) return false;
        // Rebind metadata as well as media, even when the previous page read has not returned.
        resolve();
        return true;
    }

    private void confirmDownload() {
        if (!prepared || local != null) return;
        if (item.details.subtitleLanguages != item.tracks.size()) {
            showBookmarkStatus(tr("Some caption tracks are unavailable. This video can’t be downloaded."), true);
            return;
        }
        if (!measured) {
            confirmWhenReady = true;
            showBookmarkStatus(tr("Checking size…"), false);
            return;
        }
        confirmWhenReady = false;
        bookmarkStatus.setVisibility(View.GONE);
        VideoFiles.Plan confirmed = plan;
        DownloadViews.video(this, theme, options, confirmed, () -> {
            if (files.start(confirmed, NativeVideoActivity::validate).plan != confirmed) {
                showBookmarkStatus(tr("Finish the current download first."), true);
                return;
            }
            refreshTransfer();
        });
    }

    private void removeCopy() {
        DownloadViews.remove(this, theme, options, local, bookmarked, () -> {
            if (!files.remove(local)) {
                showBookmarkStatus(tr("Couldn’t remove download."), true);
                return;
            }
            if (getIntent().getBooleanExtra("offline", false) || base == null) { finish(); return; }
            keepPosition();
            releaseMedia();
            item = null;
            local = null;
            captions = -1;
            cues = null;
            sourceIndex = 0;
            poster = null;
            plan = null;
            localStatus.setVisibility(View.GONE);
            resolve();
        });
    }

    private void chooseCaptions() {
        if (prepared && video.isPlaying()) {
            video.pause();
            updatePlay(false);
        }
        DownloadViews.captions(this, theme, cc, item.tracks, captions, this::loadCaptions);
    }

    private void loadCaptions(int index) {
        int request = requests.beginCaption();
        captions = index;
        cues = null;
        updateCue(position);
        if (index < 0 || index >= item.tracks.size()) {
            captions = -1;
            return;
        }
        ArchiveVideo selectedItem = item;
        VideoFiles.Track track = selectedItem.tracks.get(index);
        (local == null ? reads : localReads).execute(() -> {
            try {
                byte[] data = "file".equals(track.url.getScheme())
                    ? Files.readAllBytes(new File(track.url).toPath())
                    : NomadLibrary.read(track.url, null, VideoFiles.CAPTION_LIMIT);
                VideoFiles.Cues ready = new VideoFiles.Cues(data);
                runOnUiThread(() -> {
                    if (isDestroyed() || item != selectedItem
                            || !requests.currentCaption(request, track, item.tracks, captions)) return;
                    cues = ready;
                    updateCue(position);
                });
            } catch (IOException | RuntimeException unavailable) {
                runOnUiThread(() -> {
                    if (isDestroyed() || item != selectedItem
                            || !requests.currentCaption(request, track, item.tracks, captions)) return;
                    captions = -1;
                    updateCue(position);
                    showBookmarkStatus(tr("Captions unavailable."), true);
                });
            }
        });
    }

    private void updateCue(int milliseconds) {
        if (cc == null || cue == null) return;
        int underline = android.graphics.Paint.UNDERLINE_TEXT_FLAG;
        cc.setPaintFlags(captions >= 0 ? cc.getPaintFlags() | underline : cc.getPaintFlags() & ~underline);
        cc.setSelected(captions >= 0);
        String visible = cues == null ? "" : cues.at(milliseconds);
        if (visible.contentEquals(cue.getText())) return;
        cue.setText(visible);
        cue.setVisibility(visible.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void toggleFullscreen() {
        fullScreen = !fullScreen;
        int other = fullScreen ? View.GONE : View.VISIBLE;
        int screenHeight = scroll.getHeight() + mast.getHeight() - mast.getPaddingTop();
        mast.setVisibility(other);
        if (fullScreen) progress.setVisibility(View.GONE);
        else refreshTransfer();
        information.setVisibility(other);
        videoInformation.setVisibility(item == null ? View.GONE : other);
        bookmarkStatus.setVisibility(fullScreen || bookmarkStatus.length() == 0 ? View.GONE : View.VISIBLE);
        if (landscape && fullScreen) inlineScroll = scroll.getScrollY();
        padBody();
        body.getLayoutParams().width = fullScreen ? MATCH
            : dp(Math.min(getResources().getConfiguration().screenWidthDp, 768));
        slot.setLayoutParams(fullScreen
            ? new LinearLayout.LayoutParams(MATCH, screenHeight)
            : inlineMedia);
        if (fullScreen) scroll.scrollTo(0, 0);
        applyBarStyle();
        root.requestApplyInsets();
        expand.setContentDescription(fullScreen ? tr("Exit fullscreen") : tr("Fullscreen"));
    }

    private void installInsets() {
        applyBarStyle();
        if (Build.VERSION.SDK_INT < 30) return;
        getWindow().setDecorFitsSystemWindows(false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarContrastEnforced(false);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            android.graphics.Insets edges = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            root.setPadding(edges.left, fullScreen ? edges.top : 0, edges.right, edges.bottom);
            mast.setPadding(0, edges.top, 0, 0);
            return WindowInsets.CONSUMED;
        });
        root.requestApplyInsets();
    }

    private void applyBarStyle() {
        // With edge-to-edge enabled the root supplies both system bar backgrounds.
        root.setBackgroundColor(fullScreen ? Color.BLACK : theme.paper);
        boolean darkStatus = !fullScreen && theme == ReaderTheme.DAYLIGHT;
        boolean darkNavigation = !fullScreen && theme != ReaderTheme.NIGHT;
        if (Build.VERSION.SDK_INT < 30) {
            getWindow().setStatusBarColor(fullScreen ? Color.BLACK : theme.mast);
            getWindow().setNavigationBarColor(fullScreen ? Color.BLACK : theme.paper);
            View decor = getWindow().getDecorView();
            int flags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            decor.setSystemUiVisibility((decor.getSystemUiVisibility() & ~flags)
                | (darkStatus ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR : 0)
                | (darkNavigation ? View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0));
            return;
        }
        WindowInsetsController controller = getWindow().getInsetsController();
        if (controller != null) {
            int flags = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            int style = (darkStatus ? WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS : 0)
                | (darkNavigation ? WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS : 0);
            controller.setSystemBarsAppearance(style, flags);
            if (landscape) {
                if (fullScreen) {
                    controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    controller.hide(WindowInsets.Type.systemBars());
                } else {
                    controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_DEFAULT);
                    controller.show(WindowInsets.Type.systemBars());
                }
            }
        }
    }

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    private TextView label(CharSequence text, int sp, int color) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(sp);
        view.setTextColor(color);
        return view;
    }

    private ImageButton mediaControl(int icon, String description) {
        ImageButton control = new ImageButton(this);
        control.setImageResource(icon);
        control.setImageTintList(ColorStateList.valueOf(Color.WHITE));
        control.setBackground(buttonBackground(Color.WHITE, Color.TRANSPARENT, false));
        control.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        control.setPadding(dp(10), dp(10), dp(10), dp(10));
        control.setContentDescription(description);
        return control;
    }

    private Button button(String text, int ink, int fill) {
        Button view = new Button(this);
        view.setText(text);
        view.setTextSize(16);
        view.setTextColor(ink);
        view.setAllCaps(false);
        view.setStateListAnimator(null);
        view.setMinHeight(dp(48));
        view.setMinimumHeight(0);
        view.setMinWidth(0);
        view.setMinimumWidth(0);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(4), 0, dp(8), 0);
        view.setBackground(buttonBackground(ink, fill, false));
        return view;
    }

    private RippleDrawable buttonBackground(int ink, int fill, boolean outlined) {
        GradientDrawable normal = shape(fill, theme.controlRadius);
        if (outlined) normal.setStroke(dp(1), theme.edge);
        GradientDrawable focused = shape(fill, theme.controlRadius);
        focused.setStroke(dp(2), ink == Color.WHITE ? Color.WHITE : theme.focus);
        android.graphics.drawable.StateListDrawable background = new android.graphics.drawable.StateListDrawable();
        background.addState(new int[]{android.R.attr.state_focused}, focused);
        background.addState(new int[0], normal);
        return new RippleDrawable(ColorStateList.valueOf(0x40a0a0a0), background, shape(Color.WHITE, 6));
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable result = new GradientDrawable();
        result.setColor(color);
        result.setCornerRadius(dp(radius));
        return result;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
