package local.console.switcher;

import android.app.Activity;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.WebChromeClient;
import android.webkit.ConsoleMessage;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Toast;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

/** Separate from STRIDE's local HTML and motor-control JavaScript bridge. */
public final class WebViewer extends Activity {
    private final String youtube = "https://www.youtube.com/";
    private final String peloton = "https://members.onepeloton.com/";
    private static final String PELOTON_CHUNKS = "https://members.onepeloton.com/_next/static/chunks/";
    // Match the exact deployment, including the shared live and on-demand player.
    private static final List<String> COMPATIBLE_CHUNKS = Arrays.asList(
        "main-0d8f543451e56693.js",
        "pages/_app-243efa9122be6714.js",
        "56615.a97e90dd1ef24c4e.js"
    );
    private static final String TAG = "PelotonViewer";
    private FrameLayout root;
    private WebView web;
    private EditText address;
    private View video;
    private WebChromeClient.CustomViewCallback videoCallback;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN
            | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        root.addView(page);
        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        controls.setPadding(12, 0, 12, 0);
        controls.setBackgroundColor(Color.rgb(12, 28, 40));
        page.addView(controls, new LinearLayout.LayoutParams(-1, 72));
        addButton(controls, "Back", v -> onBackPressed());
        addButton(controls, "YouTube", v -> load(youtube));
        addButton(controls, "Peloton", v -> load(peloton));
        address = new EditText(this);
        address.setSingleLine(true);
        address.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        address.setHint("https://");
        address.setTextColor(Color.WHITE);
        address.setHintTextColor(Color.LTGRAY);
        address.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_GO) return false;
            load(address.getText().toString());
            return true;
        });
        controls.addView(address, new LinearLayout.LayoutParams(0, -2, 1));
        addButton(controls, "Go", v -> load(address.getText().toString()));
        addButton(controls, "Close", v -> finish());
        web = new WebView(this);
        WebSettings settings = web.getSettings();
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setSupportMultipleWindows(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return compatibleScript(request);
            }

            @Override public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse error) {
                if (request.getUrl().toString().startsWith(peloton)) {
                    Log.w(TAG, "HTTP " + error.getStatusCode() + (request.isForMainFrame() ? " page" : " resource"));
                }
            }

            @Override public void onReceivedError(WebView view, WebResourceRequest request, android.webkit.WebResourceError error) {
                if (request.isForMainFrame() && request.getUrl().toString().startsWith(peloton)) {
                    Log.w(TAG, "Page load failed: " + error.getErrorCode());
                }
            }

            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return !isHttps(request.getUrl());
            }
            @Override public void onPageStarted(WebView view, String url, android.graphics.Bitmap icon) {
                address.setText(url);
            }

            @Override public void onPageFinished(WebView view, String url) {
                if (url.startsWith(peloton)) {
                    view.postDelayed(() -> {
                        if (view == web && !isDestroyed() && url.equals(view.getUrl())) {
                            view.evaluateJavascript("!!(document.body && document.body.innerText.trim())",
                                visible -> Log.i(TAG, "Page has text: " + visible));
                        }
                    }, 3500);
                }
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onConsoleMessage(ConsoleMessage message) {
                if (message.messageLevel() == ConsoleMessage.MessageLevel.ERROR
                        && message.sourceId().startsWith(PELOTON_CHUNKS)) {
                    String type = "error";
                    for (String name : new String[]{"SyntaxError", "ReferenceError", "TypeError", "RangeError"}) {
                        if (message.message().contains(name)) type = name;
                    }
                    String file = Uri.parse(message.sourceId()).getLastPathSegment();
                    if (file == null || !file.matches("[a-zA-Z0-9_~-]+[.-][a-f0-9]{16}\\.js")) {
                        file = "script";
                    }
                    Log.w(TAG, type + " in " + file + " at line " + message.lineNumber());
                }
                return true;
            }

            @Override public void onShowCustomView(View view, CustomViewCallback callback) {
                if (video != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                video = view;
                videoCallback = callback;
                root.addView(view, new FrameLayout.LayoutParams(-1, -1));
            }
            @Override public void onHideCustomView() {
                closeVideo();
            }
        });
        page.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        web.requestFocus();
        if (state == null || web.restoreState(state) == null) load(youtube);
    }

    private WebResourceResponse compatibleScript(WebResourceRequest request) {
        if (!"GET".equals(request.getMethod()) || request.isForMainFrame()) return null;
        String url = request.getUrl().toString();
        if (!url.startsWith(PELOTON_CHUNKS)) return null;
        String path = url.substring(PELOTON_CHUNKS.length());
        if (!COMPATIBLE_CHUNKS.contains(path)) return null;
        String file = request.getUrl().getLastPathSegment();
        try {
            WebResourceResponse response = new WebResourceResponse("application/javascript", "UTF-8",
                getAssets().open("peloton/" + file));
            Log.i(TAG, "Using WebView 83 script: " + file);
            return response;
        } catch (IOException missing) {
            // A new site deployment must use its own matching scripts.
            return null;
        }
    }

    private void addButton(LinearLayout bar, String label, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setOnClickListener(listener);
        bar.addView(button, new LinearLayout.LayoutParams(140, 60));
    }

    static boolean isHttps(Uri uri) {
        return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
            && !uri.getHost().isEmpty() && uri.getUserInfo() == null;
    }

    private void load(String value) {
        String url = value.trim();
        if (!url.contains("://")) url = "https://" + url;
        if (!isHttps(Uri.parse(url))) {
            Toast.makeText(this, "Enter an HTTPS web address.", Toast.LENGTH_SHORT).show();
            return;
        }
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(address.getWindowToken(), 0);
        web.requestFocus();
        web.loadUrl(url);
    }

    private void closeVideo() {
        if (video == null) return;
        root.removeView(video);
        video = null;
        WebChromeClient.CustomViewCallback callback = videoCallback;
        videoCallback = null;
        callback.onCustomViewHidden();
    }

    @Override public void onBackPressed() {
        if (video != null) closeVideo();
        else if (web.canGoBack()) web.goBack();
        else finish();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        web.saveState(state);
    }

    @Override protected void onPause() {
        closeVideo();
        web.onPause();
        web.pauseTimers();
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        web.resumeTimers();
        web.onResume();
    }

    @Override protected void onDestroy() {
        web.stopLoading();
        ((LinearLayout) web.getParent()).removeView(web);
        web.destroy();
        super.onDestroy();
    }
}
