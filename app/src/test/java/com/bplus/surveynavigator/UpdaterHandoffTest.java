package com.bplus.surveynavigator;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class UpdaterHandoffTest {
    @Test public void noInstallerReportsFailureRatherThanCrashing() {
        Activity a = Robolectric.buildActivity(Activity.class).setup().get();
        final int[] calls = {0};
        Updater.finishDownload(a, () -> { throw new ActivityNotFoundException("No installer available"); }, null, (ok, message, offer) -> {
            assertFalse(ok); assertEquals("No installer available", message); assertNull(offer); calls[0]++;
        });
        assertEquals(1, calls[0]); assertFalse(Updater.busy());
    }
    @Test public void finishingActivityDoesNotStartAnInstaller() {
        Activity a = Robolectric.buildActivity(Activity.class).setup().get(); a.finish();
        final int[] calls = {0};
        Updater.finishDownload(a, () -> fail("must not launch"), null, (ok, message, offer) -> {
            assertFalse(ok); assertNull(offer); calls[0]++;
        });
        assertEquals(1, calls[0]);
    }
}
