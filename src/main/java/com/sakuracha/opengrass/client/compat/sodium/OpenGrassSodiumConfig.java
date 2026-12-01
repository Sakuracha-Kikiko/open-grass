package com.sakuracha.opengrass.client.compat.sodium;

import com.sakuracha.opengrass.client.gui.SettingsScreen;
import net.caffeinemc.mods.sodium.api.config.ConfigEntryPoint;
import net.caffeinemc.mods.sodium.api.config.structure.ConfigBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Registers Open Grass with Sodium's video settings screen.
 *
 * <p>Sodium replaces the vanilla video settings screen, so the entry button added by
 * {@link com.sakuracha.opengrass.client.gui.VideoSettingsEntry} would never be visible. Through
 * Sodium's public configuration API, a page is added to the page list of that screen instead; it
 * opens the regular Open Grass settings screen, passing Sodium's screen along as the parent so
 * closing it returns to Sodium.</p>
 *
 * <p>This class is only loaded by Sodium, which looks it up through the
 * {@code sodium:config_api_user} mod property in {@code neoforge.mods.toml}. It is therefore safe
 * to ship without a hard dependency on Sodium.</p>
 *
 * @author Sakuracha Kikiko
 */
public final class OpenGrassSodiumConfig implements ConfigEntryPoint {
    private static final Logger LOGGER = LoggerFactory.getLogger("Open Grass");
    private static final Component PAGE_NAME = Component.translatable("open_grass.sodium.page");

    @Override
    public void registerConfigLate(ConfigBuilder builder) {
        builder.registerOwnModOptions()
                .addPage(builder.createExternalPage()
                        .setName(PAGE_NAME)
                        .setScreenConsumer(parent -> Minecraft.getInstance().setScreen(new SettingsScreen(parent))));
        LOGGER.debug("Registered the Open Grass page in Sodium's video settings screen.");
    }
}
