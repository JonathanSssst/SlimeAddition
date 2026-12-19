package dev.slimeaddition;

import dev.slimeaddition.protocol.AnalyzerWire.Device;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.text.Text;

/** Short-lived client marker for the device explicitly selected by the player. */
final class AnalyzerLocator {
    private ClientWorld world;
    private Device target;
    private int remaining;

    void set(ClientWorld world, Device target) {
        this.world = world;
        this.target = target;
        remaining = 300;
    }

    void clear() {
        world = null;
        target = null;
        remaining = 0;
    }

    void tick(MinecraftClient client) {
        if (target == null) return;
        if (client.world != world
                || client.player == null
                || client.player.isDead()
                || remaining <= 0) {
            clear();
            return;
        }
        var player = client.player;
        double x = target.x(), y = target.y(), z = target.z();
        double distance = player.squaredDistanceTo(x + .5, y + .5, z + .5);
        boolean loaded = world.isChunkLoaded(target.x() >> 4, target.z() >> 4);
        if (remaining % 20 == 0)
            player.sendMessage(
                    Text.literal(
                            "定位 · "
                                    + target.name()
                                    + " · "
                                    + AnalyzerTopology.coordinates(target)
                                    + " · "
                                    + Math.round(Math.sqrt(distance))
                                    + " 格"
                                    + (loaded ? "" : " · 区块未加载")),
                    true);
        if (remaining-- % 5 != 0 || distance > 48 * 48 || !loaded || client.currentScreen != null)
            return;
        for (int i = 0; i <= 4; i++) {
            double along = i * .25;
            world.addParticleClient(ParticleTypes.END_ROD, x + along, y + 1.05, z, 0, 0, 0);
            world.addParticleClient(ParticleTypes.END_ROD, x + along, y + 1.05, z + 1, 0, 0, 0);
            if (i == 0 || i == 4) continue;
            world.addParticleClient(ParticleTypes.END_ROD, x, y + 1.05, z + along, 0, 0, 0);
            world.addParticleClient(ParticleTypes.END_ROD, x + 1, y + 1.05, z + along, 0, 0, 0);
        }
    }
}
