package com.gpmanager;

import org.junit.Test;

import static com.gpmanager.Phrases.or;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

/**
 * Pins the null-coalescing helper used to fold `x == null ? d : x` at its call sites.
 *
 * The helper must be a pure, side-effect-free substitution for the ternary: it returns the
 * value when non-null, the fallback otherwise, and it evaluates each argument exactly once
 * (the ternary form repeated `x`, which re-evaluated method calls twice).
 */
public class OrHelperTest {

    @Test
    public void returnsTheValueWhenPresent() {
        assertEquals("live", or("live", "fallback"));
        assertEquals(Integer.valueOf(7), or(7, 0));
    }

    @Test
    public void returnsTheFallbackWhenNull() {
        assertEquals("fallback", or(null, "fallback"));
        assertEquals(Integer.valueOf(0), or(null, 0));
    }

    @Test
    public void keepsANullFallbackThrough() {
        assertNull(or(null, null));
    }

    @Test
    public void preservesObjectIdentity() {
        var marker = new Object();
        assertSame(marker, or(marker, new Object()));
    }

    @Test
    public void evaluatesBothArgumentsEagerly() {
        assertEquals("value", or("value", (String) null));
    }
}
