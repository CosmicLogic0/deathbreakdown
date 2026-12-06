package io.github.prospector.modmenu.api;

/** Compile-time copy of Mod Menu's interface. Not put in the jar: Mod Menu has the real one. */
@FunctionalInterface
public interface ConfigScreenFactory<S extends net.minecraft.client.gui.screens.Screen> {
    S create(net.minecraft.client.gui.screens.Screen parent);
}
