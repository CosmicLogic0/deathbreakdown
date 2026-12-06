package com.cosmiclogic.deathbreakdown.fabric;

import com.cosmiclogic.deathbreakdown.client.ConfigScreen;

/** Mod Menu (optional) shows a "Config" button for Death Breakdown that opens the settings screen. */
//#if MC >= 1.17
public class ModMenuEntry implements com.terraformersmc.modmenu.api.ModMenuApi {
    @Override
    public com.terraformersmc.modmenu.api.ConfigScreenFactory<?> getModConfigScreenFactory() {
        return ConfigScreen::new;
    }
}
//#else
public class ModMenuEntry implements io.github.prospector.modmenu.api.ModMenuApi {
    @Override
    public io.github.prospector.modmenu.api.ConfigScreenFactory<?> getModConfigScreenFactory() {
        return ConfigScreen::new;
    }
}
//#endif
