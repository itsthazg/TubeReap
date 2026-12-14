package com.tubereap.app;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Builds and shows the legal dialogs (terms / privacy / cookies).
 * Extracted from MainActivity so the Activity only owns navigation and
 * state; this class owns just the dialog view (Single Responsibility).
 */
public final class LegalDialogs {
    private LegalDialogs() {
    }

    /** Adds the dialog to {@code root} and returns its overlay. */
    public static FrameLayout show(Context context, final FrameLayout root,
                                   final Ui ui, final Theme theme,
                                   final Lang lang, String kind) {
        String title;
        String key;
        if ("privacy".equals(kind)) {
            title = lang.s("privacyTitle");
            key = "privacySections";
        } else if ("cookies".equals(kind)) {
            title = lang.s("cookieTitle");
            key = "cookieSections";
        } else {
            title = lang.s("termsTitle");
            key = "termsSections";
        }

        final FrameLayout overlay = new FrameLayout(context);
        overlay.setBackgroundColor(theme.overlay);
        overlay.setClickable(true);
        final Runnable close = new Runnable() {
            @Override
            public void run() {
                root.removeView(overlay);
            }
        };
        overlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                close.run();
            }
        });

        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(ui.rounded(theme.surface, theme.line, 1, Ui.R_PANEL));
        card.setElevation(ui.dp(18));
        card.setClickable(true);

        LinearLayout head = new LinearLayout(context);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(ui.dp(20), ui.dp(12), ui.dp(8), ui.dp(12));
        TextView heading = ui.text(title, 18, 700, theme.ink);
        heading.setLetterSpacing(-0.02f);
        head.addView(heading, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(Components.iconButton(ui, R.drawable.ic_close, close));
        card.addView(head, ui.match());
        card.addView(ui.divider());

        ScrollView body = new ScrollView(context);
        body.setVerticalScrollBarEnabled(true);
        LinearLayout sections = ui.column();
        sections.setPadding(ui.dp(20), 0, ui.dp(20), ui.dp(18));
        body.addView(sections, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        for (String[] pair : lang.pairs(key)) {
            TextView sectionTitle = ui.text(pair[0], 14.5f, 600, theme.ink);
            LinearLayout.LayoutParams sectionParams = ui.match();
            sectionParams.topMargin = ui.dp(16);
            sections.addView(sectionTitle, sectionParams);

            TextView paragraph = ui.text(pair[1], 13.5f, 400, theme.muted);
            paragraph.setLineSpacing(ui.dp(3), 1.35f);
            LinearLayout.LayoutParams paragraphParams = ui.match();
            paragraphParams.topMargin = ui.dp(5);
            sections.addView(paragraph, paragraphParams);
        }
        TextView updated = ui.text(lang.s("termsUpdated"), 11, 400, theme.muted);
        LinearLayout.LayoutParams updatedParams = ui.match();
        updatedParams.topMargin = ui.dp(20);
        sections.addView(updated, updatedParams);

        int screenHeight = context.getResources().getDisplayMetrics().heightPixels;
        int bodyHeight = Math.min(Math.round(screenHeight * 0.66f), ui.dp(560));
        card.addView(body, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, bodyHeight));

        int screenWidth = context.getResources().getDisplayMetrics().widthPixels;
        int cardWidth = Math.min(ui.dp(640), Math.round(screenWidth * 0.92f));
        overlay.addView(card, new FrameLayout.LayoutParams(
                cardWidth, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        root.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        return overlay;
    }
}
