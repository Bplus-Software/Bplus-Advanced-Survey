package com.bplus.surveynavigator;
import static org.junit.Assert.*;
import org.junit.Test;
public class UpdaterFallbackTest {
    private static final String ATOM = "<feed><entry><link rel=\"alternate\" href=\"https://github.com/Bplus-Software/Bplus-Advanced-Survey/releases/tag/advanced-v1.0.99\"/></entry>"
        + "<entry><link href=\"https://github.com/Bplus-Software/Bplus-Advanced-Survey/releases/tag/advanced-v1.0.11\"/></entry>"
        + "<entry><link href=\"https://github.com/Bplus-Software/Bplus-Advanced-Survey/releases/tag/v1.0.7\"/></entry></feed>";
    @Test public void atomFallbackOffersNewerRelease() throws Exception {
        UpdateRules.Offer o = UpdateRules.pick(Updater.fromAtom(Updater.REPO, ATOM), "1.0.11");
        assertNotNull(o); assertEquals("1.0.99", o.version);
        assertTrue(o.apkUrl.endsWith("/advanced-v1.0.99/bplus-advanced-survey-1.0.99.apk"));
        assertTrue(o.sumsUrl.contains("SHA256SUMS-1.0.99"));
    }
    @Test public void atomFallbackNoNewerIsNull() throws Exception {
        assertNull(UpdateRules.pick(Updater.fromAtom(Updater.REPO, ATOM), "1.0.99"));
    }
    @Test public void emptyFeedIsNull() throws Exception { assertNull(UpdateRules.pick(Updater.fromAtom(Updater.REPO, "<feed/>"), "1.0.11")); }
}
