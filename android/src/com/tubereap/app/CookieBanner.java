package com.tubereap.app;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Builds the cookie-consent banner view. Extracted from MainActivity:
 * the Activity owns consent state and placement, this class owns the
 * banner's look (Single Responsibility).
 */
public final class CookieBanner {
    private CookieBanner() {
    }

    public static FrameLayout build(Context context, final Ui ui, final Theme theme,
                                    final Lang lang, final Runnable onAccept,
                                    final Runnable onLearn) {
        FrameLayout banner = new FrameLayout(context);

        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(14));
        card.setBackground(ui.rounded(theme.surface, theme.line, 1, 14));
        card.setElevation(ui.dp(10));

        TextView text = ui.text(lang.s("cookieBannerText"), 13, 400, theme.muted);
        text.setLineSpacing(ui.dp(2), 1.3f);
        card.addView(text, ui.match());

        LinearLayout actions = new LinearLayout(context);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actionsParams = ui.match();
        actionsParams.topMargin = ui.dp(10);
        card.addView(actions, actionsParams);

        final Ui.Action learn = ui.secondaryButton(lang.s("cookieLearn"), 0);
        learn.view.setMinimumHeight(ui.dp(36));
        learn.view.setMinimumWidth(0);
        learn.label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        learn.view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                onLearn.run();
            }
        });
        actions.addView(learn.view, ui.wrap());

        final Ui.Action accept = ui.downloadButton(lang.s("cookieAccept"), 0);
        accept.view.setMinimumHeight(ui.dp(36));
        accept.view.setMinimumWidth(0);
        accept.label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        accept.view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                onAccept.run();
            }
        });
        LinearLayout.LayoutParams acceptParams = ui.wrap();
        acceptParams.leftMargin = ui.dp(8);
        actions.addView(accept.view, acceptParams);

        banner.addView(card, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return banner;
    }
}
