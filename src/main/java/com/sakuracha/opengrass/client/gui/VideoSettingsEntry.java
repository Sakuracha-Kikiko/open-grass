package com.sakuracha.opengrass.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * Adds an Open Grass entry button to the vanilla video settings screen.
 *
 * <p>The vanilla screen only offers room for a widget next to its centered "Done" button, so the entry
 * is placed in the free space at the bottom-left corner of the screen. When the window is too narrow
 * for that, it is moved to the title row instead.</p>
 *
 * @author Sakuracha Kikiko
 */
public final class VideoSettingsEntry {
    private static final Component LABEL = Component.literal("Open Grass");
    private static final int BUTTON_WIDTH = 120;
    private static final int BUTTON_HEIGHT = 20;
    private static final int MARGIN = 8;
    private static final int HEADER_AND_FOOTER_HEIGHT = 33;
    private static final int DONE_WIDTH = 200;
    private static final int MIN_BUTTON_WIDTH = 60;
    private static final int ABSOLUTE_MIN_BUTTON_WIDTH = 48;

    private VideoSettingsEntry() {
    }

    public static void onScreenInit(ScreenEvent.Init.Post event) {
        var screen = event.getScreen();
        if (!(screen instanceof VideoSettingsScreen)) {
            return;
        }

        for (var listener : event.getListenersList()) {
            if (listener instanceof EntryButton) {
                return;
            }
        }

        event.addListener(new EntryButton(screen));
    }

    /**
     * Keeps the entry button in place when the video settings screen is resized. Options screens do not
     * rebuild their widgets on resize, so the position has to be updated manually.
     */
    public static void onClientTick(ClientTickEvent.Post event) {
        if (!(Minecraft.getInstance().screen instanceof VideoSettingsScreen screen)) {
            return;
        }

        for (var listener : screen.children()) {
            if (listener instanceof EntryButton button) {
                place(button, screen);
                return;
            }
        }
    }

    private static void place(EntryButton button, Screen screen) {
        int doneLeft = (screen.width - DONE_WIDTH) / 2;
        int buttonWidth = Math.min(BUTTON_WIDTH, doneLeft - MARGIN * 2);
        int x = MARGIN;
        int y = screen.height - HEADER_AND_FOOTER_HEIGHT + (HEADER_AND_FOOTER_HEIGHT - BUTTON_HEIGHT + 1) / 2;

        if (buttonWidth < MIN_BUTTON_WIDTH) {
            // No room beside the vanilla "Done" button: fall back to the title row.
            int titleWidth = Minecraft.getInstance().font.width(screen.getTitle());
            buttonWidth = Math.min(BUTTON_WIDTH, (screen.width - titleWidth) / 2 - MARGIN * 2);
            y = (HEADER_AND_FOOTER_HEIGHT - BUTTON_HEIGHT) / 2;
        }

        button.setX(x);
        button.setY(y);
        button.setWidth(Math.max(buttonWidth, ABSOLUTE_MIN_BUTTON_WIDTH));
        button.setHeight(BUTTON_HEIGHT);
    }

    private static final class EntryButton extends Button {
        private EntryButton(Screen parent) {
            super(0, 0, BUTTON_WIDTH, BUTTON_HEIGHT, LABEL,
                    button -> Minecraft.getInstance().setScreen(new SettingsScreen(parent)),
                    Button.DEFAULT_NARRATION);
            place(this, parent);
        }
    }
}
