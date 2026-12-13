package com.chatterbox.easychat;

import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/** Activities extend this so appearance preferences and edge-to-edge are applied everywhere. */
public abstract class BaseActivity extends AppCompatActivity {

    private int baseTopBarHeight = -1;
    private int baseBottomBarHeight = -1;
    private int basePagerBottom = -1;
    private int baseDividerBottom = -1;
    private View authContent;
    private int authLeft;
    private int authTop;
    private int authRight;
    private int authBottom;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.applyNightMode(this);
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
    }

    @Override
    public void setContentView(int layoutResID) {
        super.setContentView(layoutResID);
        applyEdgeToEdgeInsets();
    }

    /** One owner for system-bar padding: status bar on the top bar, nav bar on the bottom bar. */
    private void applyEdgeToEdgeInsets() {
        View root = ((ViewGroup) findViewById(android.R.id.content)).getChildAt(0);
        if (root == null) {
            return;
        }
        authContent = findViewById(R.id.auth_content);
        if (authContent != null) {
            authLeft = authContent.getPaddingLeft();
            authTop = authContent.getPaddingTop();
            authRight = authContent.getPaddingRight();
            authBottom = authContent.getPaddingBottom();
        }
        View topBar = findViewById(R.id.toolbar);
        View bottomBar = findViewById(R.id.bottom_navigation);
        View pager = findViewById(R.id.main_view_pager);
        View divider = findViewById(R.id.bottom_nav_divider);

        // Material would otherwise add navigation padding to the bar a second time.
        if (bottomBar != null) {
            ViewCompat.setOnApplyWindowInsetsListener(bottomBar, (v, insets) -> insets);
        }

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets gestures = insets.getInsets(WindowInsetsCompat.Type.systemGestures());
            Insets cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout());
            int bottom = Math.max(bars.bottom, gestures.bottom);

            if (authContent != null) {
                // adjustResize owns the keyboard height; only scroll when the IME is visible.
                Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
                authContent.setPadding(authLeft + cutout.left, authTop + bars.top,
                        authRight + cutout.right, authBottom + bottom);
                if (ime.bottom > 0 && authContent instanceof ScrollView) {
                    ScrollView scrollView = (ScrollView) authContent;
                    scrollView.post(() -> scrollView.fullScroll(View.FOCUS_DOWN));
                }
                return insets;
            }

            v.setPadding(cutout.left, 0, cutout.right, bottomBar == null ? bottom : 0);

            if (topBar != null && topBar.getLayoutParams() != null
                    && topBar.getLayoutParams().height > 0) {
                if (baseTopBarHeight < 0) {
                    baseTopBarHeight = topBar.getLayoutParams().height;
                }
                topBar.getLayoutParams().height = baseTopBarHeight + bars.top;
                topBar.setPadding(topBar.getPaddingLeft(), bars.top,
                        topBar.getPaddingRight(), topBar.getPaddingBottom());
                topBar.requestLayout();
            }
            if (bottomBar != null && bottomBar.getLayoutParams() != null) {
                if (baseBottomBarHeight < 0) {
                    baseBottomBarHeight = bottomBar.getLayoutParams().height;
                }
                bottomBar.getLayoutParams().height = baseBottomBarHeight + bottom;
                bottomBar.setPadding(bottomBar.getPaddingLeft(), bottomBar.getPaddingTop(),
                        bottomBar.getPaddingRight(), bottom);
                bottomBar.requestLayout();
            }
            if (pager != null) {
                if (basePagerBottom < 0) {
                    basePagerBottom = pager.getPaddingBottom();
                }
                pager.setPadding(0, pager.getPaddingTop(), 0, basePagerBottom + bottom);
            }
            if (divider != null && divider.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) divider.getLayoutParams();
                if (baseDividerBottom < 0) {
                    baseDividerBottom = lp.bottomMargin;
                }
                lp.bottomMargin = baseDividerBottom + bottom;
                divider.requestLayout();
            }
            return insets;
        });
    }

    /** Re-creates this activity after an appearance preference changes. */
    public void applyThemeChange() {
        recreate();
    }

    @Override
    public void finish() {
        // Consistent exit transition for all screens: fade-out, 250 ms.
        overridePendingTransition(0, R.anim.dialog_exit);
        super.finish();
    }
}
