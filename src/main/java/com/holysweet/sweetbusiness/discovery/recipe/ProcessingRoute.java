package com.holysweet.sweetbusiness.discovery.recipe;

import net.minecraft.resources.ResourceLocation;

/** Facts about how a recipe is performed; tiers and prices are evaluated separately. */
public record ProcessingRoute(ResourceLocation id, Heat heat) {

    public enum Heat { UNSPECIFIED, NONE, HEATED, SUPERHEATED }

    public static final ProcessingRoute DIRECT = new ProcessingRoute(
            ResourceLocation.fromNamespaceAndPath("sweetbusiness", "direct"), Heat.UNSPECIFIED);
}
