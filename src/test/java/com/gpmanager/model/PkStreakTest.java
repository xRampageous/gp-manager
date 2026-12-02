package com.gpmanager;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class PkStreakTest
{
    @Test
    public void bestStreakKeepsTheLongestRunAndCurrentResetsOnDeath()
    {
        Session session = new Session("PK", 0L, SessionMode.AUTO);
        boolean[] kills = {true, true, true, false, true};
        for (boolean kill : kills)
        {
            session.addEncounter(kill);
        }
        assertEquals(1, session.pk().streak);
        assertEquals(3, session.pk().bestStreak);

        session.addEncounter(false);
        assertEquals(3, session.pk().bestStreak);
    }
}
