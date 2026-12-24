package com.ssalab.logger;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.ssalab.logger.data.LocalSessionStore;
import com.ssalab.logger.model.RecognitionItem;
import com.ssalab.logger.model.RecognizedAction;
import com.ssalab.logger.ui.history.RecognitionDetailsDialog;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Requires Android: real SharedPreferences JSON round-trip and restored dialog identity. */
@RunWith(AndroidJUnit4.class)
public class RecognitionPersistenceTest {
    @Test public void multipleActionsPersistAndDialogSurvivesRecreation() {
        LocalSessionStore store=new LocalSessionStore(InstrumentationRegistry.getInstrumentation().getTargetContext());
        RecognitionItem item=new RecognitionItem(); item.detailsCaptured=true; item.action="Climbing"; item.endReason="disconnected";
        for (String label:new String[]{"Jumping","Climbing"}) {
            RecognizedAction a=new RecognizedAction(); a.label=label; a.occurrences=2;
            a.firstOffsetMs=100; a.lastOffsetMs=4200; a.confidenceCount=2; a.confidenceSum=180;
            item.actions.add(a);
        }
        try {
            assertTrue(store.addRecognition(item));
            LocalSessionStore reopened=new LocalSessionStore(InstrumentationRegistry.getInstrumentation().getTargetContext());
            RecognitionItem loaded=null;
            for (RecognitionItem candidate:reopened.getRecognitions()) if(candidate.id.equals(item.id)) loaded=candidate;
            assertNotNull(loaded); assertEquals("disconnected",loaded.endReason); assertTrue(loaded.detailsCaptured); assertEquals(2,loaded.actions.size());
            assertEquals("Jumping",loaded.actions.get(0).label); assertEquals(2,loaded.actions.get(0).occurrences);
            assertEquals(90,loaded.actions.get(0).averageConfidence(),0.001f);
            assertEquals(4200,loaded.actions.get(1).lastOffsetMs);
            try (ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)) {
                scenario.onActivity(activity -> RecognitionDetailsDialog.forSession(item.id)
                        .showNow(activity.getSupportFragmentManager(),"test_details"));
                scenario.recreate();
                scenario.onActivity(activity -> {
                    RecognitionDetailsDialog dialog=(RecognitionDetailsDialog)activity.getSupportFragmentManager().findFragmentByTag("test_details");
                    assertNotNull(dialog); assertTrue(dialog.requireDialog().isShowing());
                    assertEquals(item.id,dialog.requireArguments().getString("sessionId"));
                });
            }
        } finally { store.deleteRecognition(item.id); }
    }
}
