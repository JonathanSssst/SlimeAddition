package dev.slimeaddition;

import static dev.slimeaddition.protocol.AnalyzerWire.*;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

import java.io.IOException;

final class AnalyzerLink {
    private record Payload(byte[] data) implements CustomPayload {
        static final Id<Payload> ID = new Id<>(Identifier.of(CHANNEL));
        static final PacketCodec<RegistryByteBuf, Payload> CODEC =
                PacketCodec.ofStatic(
                        (buf, p) -> buf.writeBytes(p.data),
                        buf -> {
                            if (buf.readableBytes() > MAX_BYTES) {
                                buf.skipBytes(buf.readableBytes());
                                return new Payload(new byte[0]);
                            }
                            byte[] data = new byte[buf.readableBytes()];
                            buf.readBytes(data);
                            return new Payload(data);
                        });

        @Override
        public Id<Payload> getId() {
            return ID;
        }
    }

    private final AnalyzerLocator locator = new AnalyzerLocator();
    private boolean sent, compatible, lines, topology;
    private long lastOpen, heartbeat;
    private AnalyzerSession session;
    private String status = "正在检查桥接";
    private ClientWorld world;

    void register() {
        PayloadTypeRegistry.playC2S().register(Payload.ID, Payload.CODEC);
        PayloadTypeRegistry.playS2C().register(Payload.ID, Payload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(
                Payload.ID,
                (payload, ctx) -> {
                    try {
                        receive(ctx.client(), decode(payload.data));
                    } catch (IOException invalid) {
                        stop("桥接消息无效", true);
                    }
                });
        ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, client) -> {
                    locator.clear();
                    stop("已断开连接", false);
                    lastOpen = 0;
                    sent = compatible = false;
                });
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void send(Message message) {
        if (!ClientPlayNetworking.canSend(Payload.ID)) return;
        try {
            ClientPlayNetworking.send(new Payload(encode(message)));
        } catch (IOException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private void receive(MinecraftClient client, Message msg) {
        if (msg instanceof Hello hello) {
            compatible = sent && hello.version() == VERSION && (hello.capabilities() & READ) != 0;
            lines = (hello.capabilities() & LINES) != 0;
            topology = (hello.capabilities() & TOPOLOGY) != 0;
            status = compatible ? "待绑定控制器" : "桥接协议不兼容";
            if (!compatible) stop(status, false);
        } else if (compatible && msg instanceof Open open && open.session() > lastOpen) {
            lastOpen = open.session();
            if (client.world == null || client.player == null) {
                send(new Close(open.session(), ""));
                return;
            }
            stop("已切换网络", true);
            locator.clear();
            session = new AnalyzerSession(open, System.nanoTime(), lines, topology);
            world = client.world;
            heartbeat = 0;
            client.player.sendMessage(net.minecraft.text.Text.literal("网络已绑定 · 按 F8 打开工作台"), true);
        } else if (session != null) {
            session.accept(msg, System.nanoTime());
            if (session.ended()) stop(session.issue(), false);
        }
    }

    AnalyzerSession session() { return session; }
    AnalyzerLocator locator() { return locator; }
    String status() { return session != null ? session.issue() : status; }

    private void tick(MinecraftClient client) {
        locator.tick(client);
        if (client.player == null || client.getNetworkHandler() == null) {
            stop("连接已结束", false);
            return;
        }
        if (!ClientPlayNetworking.canSend(Payload.ID)) {
            stop("服务端未提供兼容桥接", false);
            sent = compatible = false;
            return;
        }
        if (!sent) {
            sent = true;
            send(new Hello(VERSION, READ | LINES | TOPOLOGY));
        }
        if (session == null) return;
        long now = System.nanoTime();
        if (client.world != world) stop("已切换世界", true);
        else if (session.stale(now)) stop("数据已过期，请重新右键控制器", true);
        else if (now >= heartbeat) {
            send(new Alive(session.open.session()));
            heartbeat = now + 2_000_000_000L;
        }
    }

    private void stop(String reason, boolean notify) {
        status = reason;
        if (session == null) return;
        if (notify) send(new Close(session.open.session(), ""));
        session.end(reason);
        world = null;
        session = null;
    }
}
