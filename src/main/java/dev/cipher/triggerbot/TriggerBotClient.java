// Java 21 | Fabric 1.21.4 client mod | entrypoint
package dev.cipher.triggerbot;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public final class TriggerBotClient implements ClientModInitializer {
    private static KeyBinding open_key, toggle_key;

    @Override
    public void onInitializeClient() {
        TBConfig.load();

        open_key = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.triggerbot.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, "category.triggerbot"));
        toggle_key = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.triggerbot.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G, "category.triggerbot"));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (toggle_key.wasPressed()) {
                TBConfig c = TBConfig.get();
                c.enabled = !c.enabled;
                TBConfig.save();
                if (mc.player != null)
                    mc.player.sendMessage(Text.literal("Триггербот: " + (c.enabled ? "§aвключён" : "§cвыключен")), true);
            }
            while (open_key.wasPressed()) {
                if (mc.currentScreen == null) mc.setScreen(new TBScreen(null));
            }
            TriggerBot.tick(mc);
        });

        HudRenderCallback.EVENT.register((ctx, tick) -> TBScreen.draw_hud(ctx));

        // touch-friendly entry point: button in the pause menu
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (screen instanceof GameMenuScreen) {
                Screens.getButtons(screen).add(ButtonWidget.builder(Text.literal("Триггербот"),
                        b -> mc.setScreen(new TBScreen(screen))).dimensions(6, 6, 90, 20).build());
            }
        });
    }
}
