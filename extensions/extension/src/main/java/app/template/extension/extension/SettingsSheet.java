package app.template.extension.extension;

import android.app.Activity;
import android.app.Dialog;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

import static app.template.extension.extension.OverlayTheme.closeButton;
import static app.template.extension.extension.OverlayTheme.dp;
import static app.template.extension.extension.OverlayTheme.round;
import static app.template.extension.extension.OverlayTheme.segmentChip;
import static app.template.extension.extension.OverlayTheme.styleSegmentChip;
import static app.template.extension.extension.OverlayTheme.text;
import static app.template.extension.extension.OverlayTheme.toast;

/**
 * Dedicated Settings bottom sheet for BYOK AI configuration (Google Gemini / OpenRouter),
 * API key management, model presets + custom model ID, and response verbosity.
 */
final class SettingsSheet {

    private SettingsSheet() {}

    static void show(final Activity activity, final Runnable onSaved) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        final OverlayTheme theme = OverlayTheme.of(activity);
        AiSettings.Config initial = AiSettings.load(activity);

        final LinearLayout sheet = new LinearLayout(activity);
        final Dialog dialog = OverlayTheme.newBottomSheetDialog(activity, theme, sheet);

        TextView title = text(activity, 18, true, theme.onSurface);
        title.setText("Settings");
        TextView subtitle = text(activity, 12, false, theme.subtle);
        subtitle.setText("AI provider, API key & defaults");
        TextView close = closeButton(activity, theme, new Runnable() {
            @Override public void run() { dialog.dismiss(); }
        });
        close.setLayoutParams(new LinearLayout.LayoutParams(dp(activity, 44), dp(activity, 48)));
        LinearLayout top = OverlayTheme.sheetHeader(activity, theme, title, subtitle, close);
        OverlayTheme.attachSheetDragDismiss(activity, dialog, sheet, top);
        sheet.addView(top);

        ScrollView scroll = new ScrollView(activity);
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(activity, 16), dp(activity, 8), dp(activity, 16), dp(activity, 20));

        // State holders
        final AiSettings.Provider[] prov = {initial.provider};
        final AiSettings.ResponseMode[] mode = {initial.responseMode};
        final String[] keys = {initial.geminiKey, initial.openrouterKey};
        final String[] models = {initial.geminiModel, initial.openrouterModel};
        final boolean[] showKey = {false};

        // 1. Provider selector
        content.addView(sectionLabel(activity, theme, "AI Provider"));
        LinearLayout provBar = new LinearLayout(activity);
        provBar.setOrientation(LinearLayout.HORIZONTAL);
        provBar.setPadding(dp(activity, 4), dp(activity, 4), dp(activity, 4), dp(activity, 4));
        provBar.setBackground(round(dp(activity, 12), theme.chip));
        final TextView gemBtn = segmentChip(activity, AiSettings.Provider.GEMINI.label);
        final TextView orBtn = segmentChip(activity, AiSettings.Provider.OPENROUTER.label);
        provBar.addView(gemBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        provBar.addView(orBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barLp.bottomMargin = dp(activity, 14);
        content.addView(provBar, barLp);

        // 2. API Key input + Show/Hide
        content.addView(sectionLabel(activity, theme, "API Key (stored locally on device)"));
        LinearLayout keyRow = new LinearLayout(activity);
        keyRow.setOrientation(LinearLayout.HORIZONTAL);
        keyRow.setGravity(Gravity.CENTER_VERTICAL);
        keyRow.setBackground(round(dp(activity, 10), theme.chip));
        keyRow.setPadding(dp(activity, 12), dp(activity, 4), dp(activity, 6), dp(activity, 4));

        final EditText keyInput = new EditText(activity);
        keyInput.setBackground(null);
        keyInput.setTextColor(theme.onSurface);
        keyInput.setHintTextColor(theme.subtle);
        keyInput.setTextSize(14);
        keyInput.setSingleLine(true);
        keyInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        keyRow.addView(keyInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView toggleVis = text(activity, 12, true, theme.accent);
        toggleVis.setText("Show");
        toggleVis.setPadding(dp(activity, 10), dp(activity, 8), dp(activity, 10), dp(activity, 8));
        keyRow.addView(toggleVis);
        LinearLayout.LayoutParams keyLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        keyLp.bottomMargin = dp(activity, 14);
        content.addView(keyRow, keyLp);

        // 3. Model header + Fetch Models button + live-filtered fetched chips + input
        LinearLayout modelHead = new LinearLayout(activity);
        modelHead.setOrientation(LinearLayout.HORIZONTAL);
        modelHead.setGravity(Gravity.CENTER_VERTICAL);
        modelHead.addView(sectionLabel(activity, theme, "Model"),
            new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView fetchBtn = text(activity, 12, true, theme.accent);
        fetchBtn.setText("↻ Fetch Models");
        fetchBtn.setPadding(dp(activity, 8), 0, dp(activity, 2), dp(activity, 6));
        modelHead.addView(fetchBtn);
        content.addView(modelHead);

        HorizontalScrollView presetScroll = new HorizontalScrollView(activity);
        presetScroll.setHorizontalScrollBarEnabled(false);
        final LinearLayout presetRow = new LinearLayout(activity);
        presetRow.setOrientation(LinearLayout.HORIZONTAL);
        presetScroll.addView(presetRow);
        LinearLayout.LayoutParams psLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        psLp.bottomMargin = dp(activity, 8);
        content.addView(presetScroll, psLp);

        final EditText modelInput = new EditText(activity);
        modelInput.setBackground(round(dp(activity, 10), theme.chip));
        modelInput.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));
        modelInput.setTextColor(theme.onSurface);
        modelInput.setHintTextColor(theme.subtle);
        modelInput.setHint("Fetch models or enter model ID");
        modelInput.setTextSize(13);
        modelInput.setSingleLine(true);
        LinearLayout.LayoutParams modLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        modLp.bottomMargin = dp(activity, 14);
        content.addView(modelInput, modLp);

        // 4. Response Mode
        content.addView(sectionLabel(activity, theme, "Response Style"));
        LinearLayout modeBar = new LinearLayout(activity);
        modeBar.setOrientation(LinearLayout.HORIZONTAL);
        modeBar.setPadding(dp(activity, 4), dp(activity, 4), dp(activity, 4), dp(activity, 4));
        modeBar.setBackground(round(dp(activity, 12), theme.chip));
        final TextView conciseBtn = segmentChip(activity, AiSettings.ResponseMode.CONCISE.label);
        final TextView detailBtn = segmentChip(activity, AiSettings.ResponseMode.DETAILED.label);
        modeBar.addView(conciseBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        modeBar.addView(detailBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams mbLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mbLp.bottomMargin = dp(activity, 12);
        content.addView(modeBar, mbLp);

        // Status banner
        final TextView status = text(activity, 12, false, theme.subtle);
        status.setVisibility(View.GONE);
        status.setPadding(dp(activity, 4), dp(activity, 2), dp(activity, 4), dp(activity, 10));
        content.addView(status);

        // 5. Action buttons: Test Key + Save Settings
        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        final TextView testBtn = text(activity, 13, true, theme.onSurface);
        testBtn.setText("Test Key");
        testBtn.setGravity(Gravity.CENTER);
        testBtn.setBackground(round(dp(activity, 12), theme.chip));
        testBtn.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12));
        LinearLayout.LayoutParams tbLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tbLp.rightMargin = dp(activity, 8);
        actions.addView(testBtn, tbLp);

        final TextView saveBtn = text(activity, 13, true, theme.onAccent);
        saveBtn.setText("Save Settings");
        saveBtn.setGravity(Gravity.CENTER);
        saveBtn.setBackground(round(dp(activity, 12), theme.accent));
        saveBtn.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12));
        actions.addView(saveBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f));
        content.addView(actions);

        scroll.addView(content);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        @SuppressWarnings("unchecked")
        final List<String>[] fetched = new List[]{
            AiSettings.cachedModels(activity, AiSettings.Provider.GEMINI),
            AiSettings.cachedModels(activity, AiSettings.Provider.OPENROUTER)
        };
        final boolean[] programmaticModelSet = {false};

        final Runnable[] renderChips = new Runnable[1];
        renderChips[0] = new Runnable() {
            @Override public void run() {
                presetRow.removeAllViews();
                int idx = prov[0] == AiSettings.Provider.OPENROUTER ? 1 : 0;
                List<String> list = fetched[idx];
                if (list.isEmpty()) {
                    TextView emptyChip = text(activity, 11, false, theme.subtle);
                    emptyChip.setText(prov[0] == AiSettings.Provider.OPENROUTER
                        ? "Tap ↻ Fetch Models to load OpenRouter models"
                        : "Enter Gemini key & tap ↻ Fetch Models");
                    emptyChip.setPadding(dp(activity, 4), dp(activity, 4), dp(activity, 4), dp(activity, 4));
                    presetRow.addView(emptyChip);
                    return;
                }
                String currentModel = modelInput.getText().toString().trim();
                String filter = currentModel.toLowerCase(Locale.ROOT);
                boolean exactMatch = list.contains(currentModel);
                int shown = 0;
                for (final String m : list) {
                    if (!exactMatch && !filter.isEmpty() && !m.toLowerCase(Locale.ROOT).contains(filter)) {
                        continue;
                    }
                    if (shown >= 30) break;
                    shown++;
                    boolean on = m.equals(currentModel);
                    TextView chip = text(activity, 11, true, on ? theme.onAccent : theme.onSurface);
                    chip.setText(m);
                    chip.setSingleLine(true);
                    chip.setEllipsize(TextUtils.TruncateAt.END);
                    chip.setBackground(round(dp(activity, 14), on ? theme.accent : theme.chip));
                    chip.setPadding(dp(activity, 10), dp(activity, 6), dp(activity, 10), dp(activity, 6));
                    LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    clp.rightMargin = dp(activity, 6);
                    chip.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            int pIdx = prov[0] == AiSettings.Provider.OPENROUTER ? 1 : 0;
                            models[pIdx] = m;
                            programmaticModelSet[0] = true;
                            modelInput.setText(m);
                            modelInput.setSelection(m.length());
                            programmaticModelSet[0] = false;
                            presetRow.post(new Runnable() {
                                @Override public void run() { renderChips[0].run(); }
                            });
                        }
                    });
                    presetRow.addView(chip, clp);
                }
            }
        };

        final Runnable triggerFetch = new Runnable() {
            @Override public void run() {
                final AiSettings.Provider p = prov[0];
                final int idx = p == AiSettings.Provider.OPENROUTER ? 1 : 0;
                String key = keyInput.getText().toString().trim();
                fetchBtn.setEnabled(false);
                fetchBtn.setText("Fetching…");
                AiClient.fetchModels(p, key, new AiClient.ModelsCallback() {
                    @Override public void onResult(List<String> list, String error) {
                        fetchBtn.setEnabled(true);
                        fetchBtn.setText("↻ Fetch Models");
                        if (error != null) {
                            status.setText("✗ " + error);
                            status.setTextColor(0xFFD93025);
                            status.setVisibility(View.VISIBLE);
                            return;
                        }
                        fetched[idx] = list;
                        AiSettings.saveCachedModels(activity, p, list);
                        if (models[idx].isEmpty() && !list.isEmpty()) {
                            models[idx] = list.get(0);
                            if (prov[0] == p) {
                                programmaticModelSet[0] = true;
                                modelInput.setText(models[idx]);
                                modelInput.setSelection(models[idx].length());
                                programmaticModelSet[0] = false;
                            }
                        }
                        if (prov[0] == p) renderChips[0].run();
                        status.setText("✓ Loaded " + list.size() + " models");
                        status.setTextColor(0xFF188038);
                        status.setVisibility(View.VISIBLE);
                    }
                });
            }
        };

        fetchBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { triggerFetch.run(); }
        });

        modelInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (!programmaticModelSet[0]) renderChips[0].run();
            }
        });

        final Runnable[] syncUi = new Runnable[1];
        syncUi[0] = new Runnable() {
            @Override public void run() {
                boolean isOr = prov[0] == AiSettings.Provider.OPENROUTER;
                styleSegmentChip(activity, gemBtn, theme, !isOr);
                styleSegmentChip(activity, orBtn, theme, isOr);
                styleSegmentChip(activity, conciseBtn, theme, mode[0] == AiSettings.ResponseMode.CONCISE);
                styleSegmentChip(activity, detailBtn, theme, mode[0] == AiSettings.ResponseMode.DETAILED);

                keyInput.setHint(isOr ? "sk-or-v1-..." : "AIza...");
                keyInput.setText(keys[isOr ? 1 : 0]);
                keyInput.setSelection(keyInput.getText().length());
                programmaticModelSet[0] = true;
                modelInput.setText(models[isOr ? 1 : 0]);
                modelInput.setSelection(modelInput.getText().length());
                programmaticModelSet[0] = false;
                renderChips[0].run();
                if (isOr && fetched[1].isEmpty()) {
                    triggerFetch.run();
                }
            }
        };

        View.OnClickListener switchProv = new View.OnClickListener() {
            @Override public void onClick(View v) {
                int oldIdx = prov[0] == AiSettings.Provider.OPENROUTER ? 1 : 0;
                keys[oldIdx] = keyInput.getText().toString().trim();
                models[oldIdx] = modelInput.getText().toString().trim();
                prov[0] = v == orBtn ? AiSettings.Provider.OPENROUTER : AiSettings.Provider.GEMINI;
                status.setVisibility(View.GONE);
                syncUi[0].run();
            }
        };
        gemBtn.setOnClickListener(switchProv);
        orBtn.setOnClickListener(switchProv);

        conciseBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                mode[0] = AiSettings.ResponseMode.CONCISE;
                styleSegmentChip(activity, conciseBtn, theme, true);
                styleSegmentChip(activity, detailBtn, theme, false);
            }
        });
        detailBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                mode[0] = AiSettings.ResponseMode.DETAILED;
                styleSegmentChip(activity, conciseBtn, theme, false);
                styleSegmentChip(activity, detailBtn, theme, true);
            }
        });

        toggleVis.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showKey[0] = !showKey[0];
                int sel = keyInput.getSelectionEnd();
                keyInput.setInputType(InputType.TYPE_CLASS_TEXT | (showKey[0]
                    ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    : InputType.TYPE_TEXT_VARIATION_PASSWORD));
                if (sel >= 0) keyInput.setSelection(Math.min(sel, keyInput.getText().length()));
                toggleVis.setText(showKey[0] ? "Hide" : "Show");
            }
        });

        testBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                AiSettings.Config cfg = buildConfig(prov[0], keys, models, keyInput, modelInput, mode[0]);
                if (!cfg.hasApiKeyOnly()) {
                    status.setText("Enter an API key first.");
                    status.setTextColor(0xFFD93025);
                    status.setVisibility(View.VISIBLE);
                    return;
                }
                if (cfg.activeModel().isEmpty()) {
                    triggerFetch.run();
                    return;
                }
                testBtn.setEnabled(false);
                status.setText("Testing " + cfg.provider.label + " (" + cfg.activeModel() + ")...");
                status.setTextColor(theme.subtle);
                status.setVisibility(View.VISIBLE);
                AiClient.testConnection(cfg, new AiClient.Callback() {
                    @Override public void onResult(String reply, String error) {
                        testBtn.setEnabled(true);
                        if (error != null) {
                            status.setText("✗ " + error);
                            status.setTextColor(0xFFD93025);
                        } else {
                            status.setText("✓ Connected (" + cfg.activeModel() + ")");
                            status.setTextColor(0xFF188038);
                        }
                    }
                });
            }
        });

        saveBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                AiSettings.Config cfg = buildConfig(prov[0], keys, models, keyInput, modelInput, mode[0]);
                AiSettings.save(activity, cfg);
                toast(activity, cfg.hasKey() ? "Saved " + cfg.activeModel() : "Settings saved");
                dialog.dismiss();
                if (onSaved != null) onSaved.run();
            }
        });

        syncUi[0].run();
        dialog.setContentView(sheet);
        OverlayTheme.showBottomSheetWindow(activity, dialog, 0f, true);
    }

    private static AiSettings.Config buildConfig(AiSettings.Provider prov, String[] keys, String[] models,
                                                 EditText keyInput, EditText modelInput,
                                                 AiSettings.ResponseMode mode) {
        int idx = prov == AiSettings.Provider.OPENROUTER ? 1 : 0;
        keys[idx] = keyInput.getText().toString().trim();
        models[idx] = modelInput.getText().toString().trim();
        return new AiSettings.Config(prov, keys[0], keys[1], models[0], models[1], mode);
    }

    private static TextView sectionLabel(Activity activity, OverlayTheme theme, String label) {
        TextView tv = text(activity, 12, true, theme.subtle);
        tv.setText(label);
        tv.setPadding(dp(activity, 2), 0, 0, dp(activity, 6));
        return tv;
    }
}
