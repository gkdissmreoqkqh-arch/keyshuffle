package com.example;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class KeyShuffle implements ClientModInitializer {
    private static final int INTERVAL = 20 * 60 * 5; // 5분 (틱)
    private static final Path BACKUP =
            FabricLoader.getInstance().getConfigDir().resolve("keyshuffle-backup.txt");

    private int ticks = 0;

    // 섞을 키 (핫바 1~9는 일부러 뺌)
    private static KeyMapping[] targets(Minecraft mc) {
        var o = mc.options;
        return new KeyMapping[] {
                o.keyUp, o.keyDown, o.keyLeft, o.keyRight,
                o.keyJump, o.keyShift, o.keySprint,
                o.keyInventory, o.keyDrop, o.keySwapOffhand,
                o.keyAttack, o.keyUse
        };
    }

    @Override
    public void onInitializeClient() {
        // 지난번에 게임이 튕겼으면 원래 키로 복구
        ClientLifecycleEvents.CLIENT_STARTED.register(this::restore);
        ClientLifecycleEvents.CLIENT_STOPPING.register(this::restore);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) ->
                mc.execute(() -> {
                    restore(mc);
                    ticks = 0;
                }));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.player == null || mc.isPaused()) return;
            ticks++;
            int left = INTERVAL - ticks;
            if (left == 200) say(mc, "10초 뒤에 조작키가 바뀜!");
            if (left <= 0) {
                ticks = 0;
                shuffle(mc);
            }
        });
    }

    private void shuffle(Minecraft mc) {
        KeyMapping[] keys = targets(mc);
        List<String> current = new ArrayList<>();
        for (KeyMapping k : keys) current.add(k.saveString());

        if (!Files.exists(BACKUP)) {
            try {
                Files.write(BACKUP, current);
            } catch (IOException e) {
                say(mc, "키 백업 실패라서 안 바꿈");
                return;
            }
        }

        // 최대한 모든 키가 달라지게 섞기
        List<String> next = new ArrayList<>(current);
        for (int i = 0; i < 100; i++) {
            Collections.shuffle(next);
            if (allDifferent(current, next)) break;
        }
        apply(keys, next);
        say(mc, "조작키가 바뀌었다!");
    }

    private static boolean allDifferent(List<String> a, List<String> b) {
        for (int i = 0; i < a.size(); i++) {
            if (a.get(i).equals(b.get(i))) return false;
        }
        return true;
    }

    private static void apply(KeyMapping[] keys, List<String> names) {
        KeyMapping.releaseAll(); // 키가 눌린 채로 남는 것 방지
        for (int i = 0; i < keys.length; i++) {
            keys[i].setKey(InputConstants.getKey(names.get(i)));
        }
        KeyMapping.resetMapping();
    }

    private void restore(Minecraft mc) {
        if (!Files.exists(BACKUP)) return;
        try {
            List<String> saved = Files.readAllLines(BACKUP);
            KeyMapping[] keys = targets(mc);
            if (saved.size() == keys.length) {
                apply(keys, saved);
                mc.options.save();
            }
            Files.delete(BACKUP);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static void say(Minecraft mc, String msg) {
        if (mc.player != null) {
            mc.player.displayClientMessage(Component.literal(msg), false);
        }
    }
}
