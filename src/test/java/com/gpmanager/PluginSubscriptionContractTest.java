package com.gpmanager;

import net.runelite.client.eventbus.EventBus;
import org.junit.Test;

/**
 * RuneLite's EventBus only registers a {@code @Subscribe} method named {@code on<EventName>}.
 * A method renamed for brevity fails at client start, after the plugin has already built its UI,
 * so the client stops the plugin again; compiling and unit tests never exercise this contract.
 */
public class PluginSubscriptionContractTest
{
    @Test
    public void everySubscribedMethodUsesTheEventBusName()
    {
        new EventBus().register(new GpManagerPlugin());
    }
}
