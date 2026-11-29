package com.chatterbox.easychat;

import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.chatterbox.easychat.utils.OnboardingPrefs;

/** Three-page first-run introduction, reachable only before phone login. */
public class OnboardingActivity extends BaseActivity {

    private static final int[] ART = {
            R.drawable.onboarding_number,
            R.drawable.onboarding_visibility,
            R.drawable.onboarding_calm
    };
    private static final int[] TITLE = {
            R.string.onboarding_title_1,
            R.string.onboarding_title_2,
            R.string.onboarding_title_3
    };
    private static final int[] BODY = {
            R.string.onboarding_body_1,
            R.string.onboarding_body_2,
            R.string.onboarding_body_3
    };
    private static final int[] ART_DESCRIPTION = {
            R.string.onboarding_art_1,
            R.string.onboarding_art_2,
            R.string.onboarding_art_3
    };
    private static final int[] PAGE_DESCRIPTION = {
            R.string.onboarding_page_1,
            R.string.onboarding_page_2,
            R.string.onboarding_page_3
    };

    private ViewPager2 pager;
    private View[] dots;
    private Button getStarted;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_onboarding);

        pager = findViewById(R.id.onboarding_pager);
        dots = new View[]{
                findViewById(R.id.onboarding_dot_1),
                findViewById(R.id.onboarding_dot_2),
                findViewById(R.id.onboarding_dot_3)
        };
        getStarted = findViewById(R.id.onboarding_get_started);

        pager.setAdapter(new PageAdapter());
        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                updatePage(position);
            }
        });
        updatePage(0);

        findViewById(R.id.onboarding_skip).setOnClickListener(v -> continueToLogin());
        getStarted.setOnClickListener(v -> continueToLogin());
    }

    private void updatePage(int position) {
        for (int i = 0; i < dots.length; i++) {
            dots[i].setBackgroundResource(i == position
                    ? R.drawable.step_indicator_active_bg
                    : R.drawable.step_indicator_bg);
            dots[i].setContentDescription(getString(PAGE_DESCRIPTION[i]));
        }
        // Keep the button's space reserved so the pager does not resize on the last page.
        getStarted.setVisibility(position == ART.length - 1 ? View.VISIBLE : View.INVISIBLE);
    }

    private void continueToLogin() {
        OnboardingPrefs.markDone(this);
        startActivity(new Intent(this, LoginPhoneNumberActivity.class));
        if (Settings.Global.getFloat(getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f) {
            overridePendingTransition(0, 0);
        } else {
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        }
        finish();
    }

    private static final class PageAdapter extends RecyclerView.Adapter<PageHolder> {
        @Override
        public PageHolder onCreateViewHolder(android.view.ViewGroup parent, int viewType) {
            View view = android.view.LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_onboarding_page, parent, false);
            return new PageHolder(view);
        }

        @Override
        public void onBindViewHolder(PageHolder holder, int position) {
            holder.art.setImageResource(ART[position]);
            holder.art.setContentDescription(holder.itemView.getContext().getString(ART_DESCRIPTION[position]));
            holder.title.setText(TITLE[position]);
            holder.body.setText(BODY[position]);
        }

        @Override
        public int getItemCount() {
            return ART.length;
        }
    }

    private static final class PageHolder extends RecyclerView.ViewHolder {
        final ImageView art;
        final TextView title;
        final TextView body;

        PageHolder(View itemView) {
            super(itemView);
            art = itemView.findViewById(R.id.onboarding_art);
            title = itemView.findViewById(R.id.onboarding_title);
            body = itemView.findViewById(R.id.onboarding_body);
        }
    }
}
