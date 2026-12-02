package com.gpmanager;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** A profile bind must cancel the previous owner's pending factory-reset auto-start. */
public class ProfileBindResumeTest
{
    @Test
    public void bindingAProfileAfterAResetCannotAutoStartASession()
    {
        Engine engine = PresentationLifecycleTest.engine();
        long now = 1_700_000_000_000L;
        engine.ensureSession(now);
        engine.resetData(now);
        engine.warmUntil = now + 10_000L;
        assertTrue("the reset fixture has a calibration cue", engine.calibrating(now + 1L));
        Engine draft = engine.prepareProfile("next", new SavedState(), now + 1_000L);
        engine.installProfile(draft, "next");
        assertFalse("the new profile has no previous owner's calibration cue",
            engine.calibrating(now + 1L));

        engine.tickAutoStart(now + 10_000L);

        assertNull("the new profile waits for gameplay or a manual Start", engine.session());
    }
}
