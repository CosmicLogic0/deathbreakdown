package io.github.prospector.modmenu.api;

/** Compile-time copy of Mod Menu's interface (only the part Death Breakdown uses). Not put in the jar: Mod Menu has the real one. */
public interface ModMenuApi {
    default ConfigScreenFactory<?> getModConfigScreenFactory() { return null; }
}
