package com.ssalab.logger;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.content.res.Configuration;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.contrib.RecyclerViewActions;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.ssalab.logger.ui.ActivityPresentation;
import com.ssalab.logger.ui.theme.ThemePreferences;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.assertTrue;

/** Real-device/emulator gates. Run with ./gradlew connectedDebugAndroidTest. */
@RunWith(AndroidJUnit4.class)
public class UiStabilityTest {
    private int previousMode;
    private int previousDefaultMode;

    @Before public void rememberTheme() {
        previousMode = ThemePreferences.getMode(InstrumentationRegistry.getInstrumentation().getTargetContext());
        previousDefaultMode = AppCompatDelegate.getDefaultNightMode();
    }

    @After public void restoreTheme() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            ThemePreferences.saveMode(InstrumentationRegistry.getInstrumentation().getTargetContext(), previousMode);
            AppCompatDelegate.setDefaultNightMode(previousDefaultMode);
        });
    }

    @Test public void lightCatalogueReopensRestoresAndKeepsWhiteSilhouettes() { exercise(AppCompatDelegate.MODE_NIGHT_NO); }
    @Test public void darkCatalogueReopensRestoresAndKeepsWhiteSilhouettes() { exercise(AppCompatDelegate.MODE_NIGHT_YES); }

    private void exercise(int mode) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            ThemePreferences.saveMode(InstrumentationRegistry.getInstrumentation().getTargetContext(), mode);
            AppCompatDelegate.setDefaultNightMode(mode);
        });
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> assertTrue("Requested theme is actually active",
                    (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == (mode == AppCompatDelegate.MODE_NIGHT_YES ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO)));
            for (int attempt=0; attempt<3; attempt++) {
                onView(withId(R.id.btnQuickHelp)).perform(click());
                onView(withText("11 hành động hỗ trợ")).perform(click());
                onView(withId(R.id.actionCatalogue)).perform(RecyclerViewActions.scrollToPosition(10));
                onView(withText("Leo thang")).check(matches(isDisplayed()));
                if (attempt == 0) scenario.recreate();
                onView(withId(R.id.actionCatalogue)).perform(RecyclerViewActions.scrollToPosition(9));
                onView(withText("Nhảy")).check(matches(isDisplayed()));
                onView(withId(R.id.btnCloseCatalogue)).perform(click());
            }
            onView(withId(R.id.navDeviceItem)).perform(click());
            onView(withId(R.id.btnInfoActions)).perform(scrollTo(), click());
            onView(withId(R.id.actionCatalogue)).perform(RecyclerViewActions.scrollToPosition(10));
            onView(withText("Leo thang")).check(matches(isDisplayed()));
            onView(withId(R.id.btnCloseCatalogue)).perform(click());
            onView(withId(R.id.tvAppVersion)).perform(scrollTo()).check(matches(isDisplayed()));
            scenario.onActivity(activity -> {
                for (ActivityPresentation.Item item : new ActivityPresentation.Item[]{ActivityPresentation.WAITING,ActivityPresentation.TRANSITION}) {
                    Drawable drawable = AppCompatResources.getDrawable(activity, item.icon);
                    Bitmap image = Bitmap.createBitmap(96,96,Bitmap.Config.ARGB_8888);
                    drawable.setBounds(0,0,96,96);drawable.draw(new Canvas(image));
                    int torso=image.getPixel(48,45);
                    assertTrue("Torso remains white in both themes", Color.alpha(torso)>245 && Color.red(torso)>245 && Color.green(torso)>245 && Color.blue(torso)>245);
                    image.recycle();
                }
            });
        }
    }
}
