package app.template.extension.extension;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Native bridge exposed as {@code window.MorpheTools} inside Amazon's WebView so Saved items,
 * BYOK AI requests (bypassing WebView CSP), Settings, and PDP Product Tools share the exact
 * same storage and native UI as the other three apps.
 */
final class MorpheToolsBridge {

    private final WebView webView;
    private int lastVisDp = -1;

    MorpheToolsBridge(WebView webView) {
        this.webView = webView;
        attachKeyboardListener(webView);
    }

    private int computeVisibleHeightDp(WebView target, android.view.View decor) {
        android.graphics.Rect visible = new android.graphics.Rect();
        decor.getWindowVisibleDisplayFrame(visible);
        android.graphics.Rect wvVisible = new android.graphics.Rect();
        int[] loc = new int[2];
        target.getLocationOnScreen(loc);
        int bottom = target.getGlobalVisibleRect(wvVisible)
            ? Math.min(wvVisible.bottom, visible.bottom)
            : visible.bottom;
        int visPx = Math.max(0, bottom - loc[1]);
        float density = target.getResources().getDisplayMetrics().density;
        return density > 0f ? Math.round(visPx / density) : visPx;
    }

    private void attachKeyboardListener(final WebView wv) {
        final Activity act = activityOf(wv.getContext());
        if (act == null || act.getWindow() == null) return;
        final android.view.View decor = act.getWindow().getDecorView();
        final java.lang.ref.WeakReference<WebView> ref = new java.lang.ref.WeakReference<>(wv);
        final android.view.ViewTreeObserver.OnGlobalLayoutListener listener =
            new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                @Override public void onGlobalLayout() {
                    WebView target = ref.get();
                    if (target == null || !target.isAttachedToWindow()) {
                        decor.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                        return;
                    }
                    int visDp = computeVisibleHeightDp(target, decor);
                    if (visDp > 0 && visDp != lastVisDp) {
                        lastVisDp = visDp;
                        final int sendDp = visDp;
                        target.post(new Runnable() {
                            @Override public void run() {
                                WebView t = ref.get();
                                if (t != null) {
                                    t.evaluateJavascript("window.__morpheKb&&window.__morpheKb(" + sendDp + ")", null);
                                }
                            }
                        });
                    }
                }
            };
        decor.getViewTreeObserver().addOnGlobalLayoutListener(listener);
    }

    @JavascriptInterface
    public int getVisibleHeightDp() {
        Activity act = activityOf(webView.getContext());
        if (act == null || act.getWindow() == null) return 0;
        return computeVisibleHeightDp(webView, act.getWindow().getDecorView());
    }

    @JavascriptInterface
    public boolean isAiEnabled() {
        return AiSettings.isAiEnabled(webView.getContext());
    }

    @JavascriptInterface
    public boolean hasAiKey() {
        return AiSettings.hasKey(webView.getContext());
    }

    @JavascriptInterface
    public int savedCount() {
        return SavedStore.size(webView.getContext());
    }

    @JavascriptInterface
    public String getSavedJson() {
        JSONArray arr = new JSONArray();
        for (Product p : SavedStore.list(webView.getContext())) {
            try {
                arr.put(SavedStore.productToJson(p));
            } catch (Throwable ignored) {}
        }
        return arr.toString();
    }

    @JavascriptInterface
    public boolean isSaved(String id) {
        return SavedStore.contains(webView.getContext(), id);
    }

    @JavascriptInterface
    public boolean toggleSaved(String productJson) {
        try {
            Product p = SavedStore.productFromJson(new JSONObject(productJson));
            return p != null && SavedStore.toggle(webView.getContext(), p);
        } catch (Throwable ignored) {
            return false;
        }
    }

    @JavascriptInterface
    public void openSettings() {
        webView.post(new Runnable() {
            @Override public void run() {
                Activity a = activityOf(webView.getContext());
                if (a == null) return;
                SettingsSheet.show(a, new Runnable() {
                    @Override public void run() {
                        webView.evaluateJavascript(
                            "window.__morpheSort&&window.__morpheSort.refresh&&window.__morpheSort.refresh()",
                            null);
                    }
                });
            }
        });
    }

    @JavascriptInterface
    public void openSaved() {
        webView.post(new Runnable() {
            @Override public void run() {
                Activity a = activityOf(webView.getContext());
                if (a != null) RankedPanel.showSaved(a);
            }
        });
    }

    @JavascriptInterface
    public void openPdpTools(final String url, final String productJson,
                             final String rankSummary, final String details) {
        webView.post(new Runnable() {
            @Override public void run() {
                Activity a = activityOf(webView.getContext());
                if (a == null) return;
                Product p = null;
                if (productJson != null && !productJson.isEmpty()) {
                    try {
                        p = SavedStore.productFromJson(new JSONObject(productJson));
                    } catch (Throwable ignored) {}
                }
                PdpToolsSheet.show(a, url, p, rankSummary, details);
            }
        });
    }

    @JavascriptInterface
    public void askAi(final String requestId, final String itemsJson, final String query) {
        final Context ctx = webView.getContext();
        if (!AiSettings.hasKey(ctx)) {
            openSettings();
            deliverAiReply(requestId, null, "Set your API key in Settings first.");
            return;
        }
        List<Product> items = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(itemsJson);
            for (int i = 0; i < arr.length(); i++) {
                Product p = SavedStore.productFromJson(arr.optJSONObject(i));
                if (p != null) items.add(p);
            }
        } catch (Throwable ignored) {}

        AiSettings.Config cfg = AiSettings.load(ctx);
        int median = Ranker.medianCount(items);
        String prompt = AiClient.buildListPrompt(items, query, false, cfg.responseMode, median);
        AiClient.ask(cfg, AiClient.systemPrompt(cfg.responseMode), prompt, new AiClient.Callback() {
            @Override public void onResult(String text, String error) {
                deliverAiReply(requestId, text, error);
            }
        });
    }

    private void deliverAiReply(final String requestId, final String text, final String error) {
        webView.post(new Runnable() {
            @Override public void run() {
                String js = "window.__morpheAiReply&&window.__morpheAiReply("
                    + JSONObject.quote(requestId == null ? "" : requestId) + ","
                    + (text == null ? "null" : JSONObject.quote(text)) + ","
                    + (error == null ? "null" : JSONObject.quote(error)) + ")";
                webView.evaluateJavascript(js, null);
            }
        });
    }

    private static Activity activityOf(Context ctx) {
        while (ctx instanceof ContextWrapper) {
            if (ctx instanceof Activity) return (Activity) ctx;
            ctx = ((ContextWrapper) ctx).getBaseContext();
        }
        return null;
    }
}
