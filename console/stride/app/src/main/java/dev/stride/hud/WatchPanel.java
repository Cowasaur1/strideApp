package dev.stride.hud;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.mozilla.geckoview.AllowOrDeny;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoRuntimeSettings;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoSessionSettings;
import org.mozilla.geckoview.GeckoView;
import org.mozilla.geckoview.MediaSession;
import org.mozilla.geckoview.StorageController;
import org.mozilla.geckoview.WebRequestError;

/** Gecko is a sibling of the local workout WebView. No workout bridge is exposed to it. */
final class WatchPanel extends FrameLayout {
    private static final String PELOTON = "https://members.onepeloton.com/";
    private static final String YOUTUBE = "https://www.youtube.com/";
    private static final int BUTTON_HEIGHT = 34;
    private static final int TOOLBAR_HEIGHT = 39;
    private static final int TAP_SIZE = 64;
    private static final int TAP_FEEDBACK_MS = 2400;
    private static final int EXIT_WIDTH = 240;
    private static final String TAP_RECEIVED = "Tap received";
    private static GeckoRuntime runtime;
    private final Runnable returnToHud;
    private final GeckoView browser;
    private final LinearLayout toolbar;
    private final TextView status;
    private final LinearLayout coachRibbon;
    private final TextView coachText;
    private final View tapRing;
    private final int touchSlop;
    private final Runnable clearTap = this::clearTapMessage;
    private boolean recentTap;
    private boolean pageLoading;
    private boolean trackingTap;
    private float tapX;
    private float tapY;
    private final Button exit;
    private GeckoSession session;
    private boolean pelotonError;
    private boolean repairing;
    private boolean disposed;
    private MediaSession media;
    private boolean fullscreen;
    private boolean canGoBack;

    WatchPanel(Activity activity, Runnable returnToHud, Runnable dismissCoach) {
        super(activity);
        this.returnToHud = returnToHud;
        setVisibility(GONE);
        if (runtime == null) {
            runtime = GeckoRuntime.create(activity.getApplicationContext(),
                new GeckoRuntimeSettings.Builder().remoteDebuggingEnabled(false)
                    .consoleOutput(false).build());
        }

        session = createSession();
        browser = new GeckoView(activity);
        addView(browser);
        touchSlop = ViewConfiguration.get(activity).getScaledTouchSlop();
        tapRing = new View(activity);
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setStroke(5, Color.rgb(57, 224, 255));
        ring.setColor(0x3329D9FF);
        tapRing.setBackground(ring);
        tapRing.setAlpha(0f);
        tapRing.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(tapRing, new LayoutParams(TAP_SIZE, TAP_SIZE));
        toolbar = new LinearLayout(activity);
        toolbar.setBackgroundColor(Color.rgb(8, 15, 35));
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.addView(button("Back", v -> {
            if (canGoBack) session.goBack();
            else returnToHud.run();
        }), new LinearLayout.LayoutParams(146, BUTTON_HEIGHT));
        toolbar.addView(button("Peloton", v -> session.loadUri(PELOTON)),
            new LinearLayout.LayoutParams(168, BUTTON_HEIGHT));
        toolbar.addView(button("YouTube", v -> session.loadUri(YOUTUBE)),
            new LinearLayout.LayoutParams(168, BUTTON_HEIGHT));
        toolbar.addView(button("Reload", v -> session.reload()),
            new LinearLayout.LayoutParams(154, BUTTON_HEIGHT));
        toolbar.addView(button("Reset Peloton", v -> confirmReset()),
            new LinearLayout.LayoutParams(190, BUTTON_HEIGHT));
        status = new TextView(activity);
        status.setTextColor(Color.rgb(112, 231, 255));
        status.setGravity(Gravity.CENTER);
        status.setTextSize(19);
        status.setSingleLine(true);
        toolbar.addView(status, new LinearLayout.LayoutParams(0, BUTTON_HEIGHT, 1));
        addView(toolbar);
        exit = button("×  EXIT VIDEO", v -> returnToHud.run());
        addView(exit);

        // A native sibling of GeckoView stays above the video, even in fullscreen.
        coachRibbon = new LinearLayout(activity);
        coachRibbon.setGravity(Gravity.CENTER_VERTICAL);
        coachRibbon.setPadding(24, 0, 24, 0);
        GradientDrawable ribbon = new GradientDrawable();
        ribbon.setColor(0xF50A1533);
        ribbon.setStroke(2, 0x6639E0FF);
        ribbon.setCornerRadius(18);
        coachRibbon.setBackground(ribbon);
        coachRibbon.setVisibility(GONE);
        coachRibbon.setOnClickListener(v -> dismissCoach.run());
        coachRibbon.addView(coachLabel("COACH", 16, 0xFF39E0FF));
        coachText = coachLabel("", 23, 0xFFEAF0FF);
        coachText.setPadding(24, 0, 24, 0);
        coachText.setMaxLines(3);
        coachText.setEllipsize(TextUtils.TruncateAt.END);
        coachRibbon.addView(coachText, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        coachRibbon.addView(coachLabel("DISMISS  ×", 16, 0xFFB8C9F5));
        addView(coachRibbon);
        setupSession();
    }

    private TextView coachLabel(String text, int size, int color) {
        TextView label = new TextView(getContext());
        label.setText(text);
        label.setTextColor(color);
        label.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
        return label;
    }

    void setCoachLine(String line) {
        coachText.setText(line);
        coachRibbon.setVisibility(line.isEmpty() ? GONE : VISIBLE);
    }

    // Observe the gesture without consuming or replaying it. Peloton can
    // update its content in place without starting a new page load.
    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                trackingTap = !repairing && x >= browser.getLeft() && x < browser.getRight()
                    && y >= browser.getTop() && y < browser.getBottom();
                if (coachRibbon.getVisibility() == VISIBLE &&
                        x >= coachRibbon.getLeft() && x < coachRibbon.getRight() &&
                        y >= coachRibbon.getTop() && y < coachRibbon.getBottom()) {
                    trackingTap = false;
                }
                if (trackingTap) {
                    tapX = x;
                    tapY = y;
                    tapRing.animate().cancel();
                    tapRing.setTranslationX(x - TAP_SIZE / 2f);
                    tapRing.setTranslationY(y - TAP_SIZE / 2f);
                    tapRing.setAlpha(1f);
                    tapRing.animate().alpha(0f).setDuration(650).start();
                    // A touch is visible immediately, even if the site is busy
                    // or Gecko handles the release asynchronously.
                    recentTap = true;
                    removeCallbacks(clearTap);
                    postDelayed(clearTap, TAP_FEEDBACK_MS);
                    if (!pageLoading && (status.length() == 0 || TAP_RECEIVED.contentEquals(status.getText()))) {
                        status.setText(TAP_RECEIVED);
                    }
                }
                break;
            case MotionEvent.ACTION_MOVE:
            case MotionEvent.ACTION_UP:
                if (trackingTap && Math.hypot(x - tapX, y - tapY) > touchSlop) {
                    trackingTap = false;
                    clearTapMessage();
                }
                if (event.getActionMasked() == MotionEvent.ACTION_UP) trackingTap = false;
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
                trackingTap = false;
                clearTapMessage();
                break;
        }
        return super.dispatchTouchEvent(event);
    }

    private void clearTapMessage() {
        recentTap = false;
        if (TAP_RECEIVED.contentEquals(status.getText())) status.setText("");
    }

    private GeckoSession createSession() {
        return new GeckoSession(new GeckoSessionSettings.Builder()
            .userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_DESKTOP)
            .viewportMode(GeckoSessionSettings.VIEWPORT_MODE_DESKTOP).build());
    }

    private void confirmReset() {
        new AlertDialog.Builder(getContext())
            .setTitle("Reset Peloton on this treadmill?")
            .setMessage("Clear Peloton’s saved browser data and sign in again once. "
                + "Your STRIDE workouts and other sites are unaffected.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Reset Peloton", (dialog, which) -> refreshPeloton(true))
            .show();
    }

    private void refreshPeloton(boolean resetLogin) {
        if (repairing || disposed || getVisibility() != VISIBLE) return;
        repairing = true;
        status.setText(resetLogin ? "Resetting Peloton…" : "Refreshing Peloton…");
        for (int i = 0; i < toolbar.getChildCount(); i++) toolbar.getChildAt(i).setEnabled(false);
        if (resetLogin) {
            hidePanel();
            setVisibility(VISIBLE);
            if (session.isOpen()) session.close();
            canGoBack = false;
            media = null;
            pelotonError = false;
            session = createSession();
            setupSession();
        }
        // Routine refreshes must preserve cookies and persistent login storage.
        long flags = resetLogin ? StorageController.ClearFlags.SITE_DATA : StorageController.ClearFlags.ALL_CACHES;
        runtime.getStorageController().clearDataFromBaseDomain("onepeloton.com", flags)
            .accept(ignored -> finishRefresh(resetLogin, true), failure -> finishRefresh(resetLogin, false));
    }

    private void finishRefresh(boolean resetLogin, boolean success) {
        if (disposed) return;
        repairing = false;
        for (int i = 0; i < toolbar.getChildCount(); i++) toolbar.getChildAt(i).setEnabled(true);
        status.setText(success ? "" : "Could not refresh Peloton.");
        Log.i("StrideWatch", (resetLogin ? "Peloton reset" : "Peloton cache refresh")
            + (success ? " completed" : " failed"));
        if (getVisibility() != VISIBLE) return;
        boolean first = !session.isOpen();
        if (first) session.open(runtime);
        browser.setSession(session);
        session.setActive(true);
        browser.requestFocus();
        if (first || pelotonError) session.loadUri(PELOTON);
    }

    private Button button(String label, OnClickListener action) {
        Button button = new Button(getContext());
        button.setAllCaps(false);
        button.setText(label);
        button.setTextColor(Color.WHITE);
        button.setTextSize(16);
        button.setPadding(0, 0, 0, 0);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setFilterTouchesWhenObscured(true);
        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.rgb(16, 27, 63));
        background.setStroke(2, Color.rgb(46, 80, 160));
        background.setCornerRadius(16);
        button.setBackground(background);
        button.setOnClickListener(action);
        return button;
    }

    // Match the 1920 × 1080 Original artwork, including the clear margins for
    // workout controls. A site's fullscreen request only expands within this box.
    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        int h = MeasureSpec.getSize(heightSpec);
        int left = Math.round(w * 272f / 1920);
        int right = w - left;
        int top = Math.round(h * 160f / 1080);
        int bottom = Math.round(h * 934f / 1080);
        int toolbarHeight = Math.round(h * TOOLBAR_HEIGHT / 1080);
        int exitHeight = Math.round(h * 35f / 1080);
        int exitTop = top + (toolbarHeight - exitHeight) / 2;
        position(browser, left, top + toolbarHeight, right, bottom);
        int exitLeft = right - Math.round(w * EXIT_WIDTH / 1920f);
        position(toolbar, left, top, exitLeft, top + toolbarHeight);
        position(exit, exitLeft, exitTop, right, exitTop + exitHeight);
        // Match the Original HUD's Coach band just above the workout controls.
        int ribbonMargin = Math.round(w * 34f / 1920);
        int ribbonTop = Math.round(h * 868f / 1080);
        int ribbonBottom = Math.round(h * 948f / 1080);
        position(coachRibbon, ribbonMargin, ribbonTop, w - ribbonMargin, ribbonBottom);
        super.onMeasure(widthSpec, heightSpec);
    }

    private static void position(View child, int left, int top, int right, int bottom) {
        LayoutParams position = (LayoutParams) child.getLayoutParams();
        position.width = right - left;
        position.height = bottom - top;
        position.leftMargin = left;
        position.topMargin = top;
    }

    private void setupSession() {
        session.setPermissionDelegate(new GeckoSession.PermissionDelegate() {
            @Override public GeckoResult<Integer> onContentPermissionRequest(GeckoSession source,
                    ContentPermission request) {
                boolean playback = request.permission == PERMISSION_AUTOPLAY_AUDIBLE
                    || request.permission == PERMISSION_AUTOPLAY_INAUDIBLE;
                Uri origin = Uri.parse(request.uri);
                boolean allowed = playback && source == session && getVisibility() == VISIBLE
                    && "https".equalsIgnoreCase(origin.getScheme())
                    && "members.onepeloton.com".equalsIgnoreCase(origin.getHost())
                    && origin.getUserInfo() == null && request.thirdPartyOrigin == null;
                Log.i("StrideWatch", "Content permission type " + request.permission
                    + (allowed ? " allowed" : " default"));
                return allowed ? GeckoResult.fromValue(ContentPermission.VALUE_ALLOW)
                    : GeckoSession.PermissionDelegate.super.onContentPermissionRequest(source, request);
            }
        });
        session.setNavigationDelegate(new GeckoSession.NavigationDelegate() {
            @Override public void onLocationChange(GeckoSession source, String url,
                    java.util.List<GeckoSession.PermissionDelegate.ContentPermission> permissions, Boolean gesture) {
                if (source != session || repairing || disposed) return;
                Uri page = Uri.parse(url);
                pelotonError = "https".equalsIgnoreCase(page.getScheme())
                    && "members.onepeloton.com".equalsIgnoreCase(page.getHost())
                    && ("/404".equals(page.getPath()) || "/404/".equals(page.getPath()));
            }

            @Override public void onCanGoBack(GeckoSession source, boolean allowed) {
                canGoBack = allowed;
            }

            @Override public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession source, LoadRequest request) {
                Uri uri = Uri.parse(request.uri);
                boolean https = "https".equalsIgnoreCase(uri.getScheme()) &&
                    uri.getHost() != null && uri.getUserInfo() == null;
                return GeckoResult.fromValue(https || "about:blank".equals(request.uri)
                    ? AllowOrDeny.ALLOW : AllowOrDeny.DENY);
            }

            @Override public GeckoResult<String> onLoadError(GeckoSession source, String url, WebRequestError error) {
                if (source != session || repairing || disposed) return null;
                pageLoading = false;
                status.setText("Page failed to load. Try Reload.");
                return null;
            }
        });
        session.setProgressDelegate(new GeckoSession.ProgressDelegate() {
            @Override public void onPageStart(GeckoSession source, String url) {
                if (source != session || repairing || disposed) return;
                pageLoading = true;
                status.setText("Loading…");
            }

            @Override public void onProgressChange(GeckoSession source, int progress) {
                if (source == session && pageLoading && !repairing && !disposed &&
                        progress > 0 && progress < 100) {
                    status.setText("Loading… " + progress + "%");
                }
            }

            @Override public void onPageStop(GeckoSession source, boolean success) {
                if (source != session || repairing || disposed || !pageLoading) return;
                pageLoading = false;
                if (!success) status.setText("Page failed to load. Try Reload.");
                else status.setText(recentTap ? TAP_RECEIVED : "");
            }
        });
        session.setContentDelegate(new GeckoSession.ContentDelegate() {
            @Override public void onFullScreen(GeckoSession source, boolean enabled) {
                if (disposed || source != session) return;
                if (enabled && getVisibility() != VISIBLE) {
                    source.exitFullScreen();
                    return;
                }
                fullscreen = enabled;
                requestLayout();
            }

            @Override public void onCrash(GeckoSession source) {
                Log.w("StrideWatch", "Browser content stopped");
                post(() -> {
                    if (!disposed && source == session) returnToHud.run();
                });
            }
        });
        session.setMediaSessionDelegate(new MediaSession.Delegate() {
            @Override public void onPlay(GeckoSession source, MediaSession playing) {
                media = playing;
                if (getVisibility() != VISIBLE) playing.pause();
            }

            @Override public void onPause(GeckoSession source, MediaSession paused) {
                media = null;
            }
        });
    }

    void showPanel() {
        setVisibility(VISIBLE);
        refreshPeloton(false);
    }

    void hidePanel() {
        if (getVisibility() != VISIBLE) return;
        setVisibility(GONE);
        setCoachLine("");
        trackingTap = false;
        recentTap = false;
        pageLoading = false;
        removeCallbacks(clearTap);
        tapRing.animate().cancel();
        tapRing.setAlpha(0f);
        status.setText("");
        if (session.isOpen()) {
            if (media != null) media.pause();
            if (fullscreen) session.exitFullScreen();
            session.setActive(false);
        }
        browser.releaseSession();
        fullscreen = false;
        toolbar.setVisibility(VISIBLE);
    }

    void dispose() {
        if (disposed) return;
        disposed = true;
        hidePanel();
        if (session.isOpen()) session.close();
        Log.i("StrideWatch", "Viewer session closed");
    }
}
