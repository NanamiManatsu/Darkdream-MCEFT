package io.github.nanamimanatsu.mceft;

import io.github.nanamimanatsu.mceft.environment.EnvironmentRounds;
import io.github.nanamimanatsu.mceft.environment.EnvironmentRounds.Listener;
import io.github.nanamimanatsu.mceft.environment.MapCourse;
import io.github.nanamimanatsu.mceft.environment.MapCourse.Gate;
import io.github.nanamimanatsu.mceft.environment.MapCourse.Phase;
import io.github.nanamimanatsu.mceft.environment.MapCourse.Progress;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/** Optional map trial. A client cannot specify a location, spawn, clock or outcome. */
final class MapChannel {
    record Start(UUID session, UUID subscription) implements CustomPacketPayload {
        static final Type<Start> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Mceft.ID, "map_start"));
        static final StreamCodec<FriendlyByteBuf, Start> CODEC = StreamCodec.of((buf, packet) -> {
            buf.writeUUID(packet.session);
            buf.writeUUID(packet.subscription);
        }, buf -> new Start(buf.readUUID(), buf.readUUID()));

        @Override public Type<Start> type() { return TYPE; }
    }

    record Anchor(ResourceLocation dimension, int x, int y, int z) {
        int targetX(Gate gate) { return x + gate.centerX(); }
    }

    /** A missing anchor and progress denote an unavailable route, e.g. on changing dimension. */
    record State(UUID session, UUID subscription, UUID raid, long elapsedMs,
                 Anchor anchor, Progress progress) implements CustomPacketPayload {
        static final Type<State> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Mceft.ID, "map_state"));
        static final StreamCodec<FriendlyByteBuf, State> CODEC = StreamCodec.of(State::encode, State::decode);

        State {
            if (elapsedMs < 0 || elapsedMs > EnvironmentRounds.DURATION_MS || (anchor == null) != (progress == null)) {
                throw new IllegalArgumentException("Invalid route state");
            }
            if (progress != null) {
                boolean counting = progress.phase() == Phase.COUNTDOWN;
                if (progress.remainingMs() < 0 || progress.remainingMs() > MapCourse.HOLD_MS
                        || counting != (progress.remainingMs() > 0)
                        || (progress.phase() != Phase.EXPIRED && (progress.phase() == Phase.SEEK_SPAWN)
                            != (progress.spawn() == null))) {
                    throw new IllegalArgumentException("Invalid extraction progress");
                }
            }
        }

        static State of(Listener listener, UUID raid, long elapsed, Anchor anchor, Progress progress) {
            return new State(listener.session(), listener.subscription(), raid, elapsed, anchor, progress);
        }

        boolean ended() {
            return progress == null || progress.phase() == Phase.EXTRACTED || progress.phase() == Phase.EXPIRED;
        }

        private static void encode(FriendlyByteBuf buf, State packet) {
            buf.writeUUID(packet.session);
            buf.writeUUID(packet.subscription);
            buf.writeUUID(packet.raid);
            buf.writeVarLong(packet.elapsedMs);
            buf.writeBoolean(packet.anchor != null);
            if (packet.anchor == null) return;
            buf.writeResourceLocation(packet.anchor.dimension);
            buf.writeInt(packet.anchor.x);
            buf.writeInt(packet.anchor.y);
            buf.writeInt(packet.anchor.z);
            buf.writeEnum(packet.progress.phase());
            buf.writeNullable(packet.progress.spawn(), FriendlyByteBuf::writeEnum);
            buf.writeVarLong(packet.progress.remainingMs());
        }

        private static State decode(FriendlyByteBuf buf) {
            var session = buf.readUUID();
            var subscription = buf.readUUID();
            var raid = buf.readUUID();
            long elapsed = buf.readVarLong();
            if (!buf.readBoolean()) return new State(session, subscription, raid, elapsed, null, null);
            var anchor = new Anchor(buf.readResourceLocation(), buf.readInt(), buf.readInt(), buf.readInt());
            var progress = new Progress(buf.readEnum(Phase.class), buf.readNullable(b -> b.readEnum(Gate.class)), buf.readVarLong());
            return new State(session, subscription, raid, elapsed, anchor, progress);
        }

        @Override public Type<State> type() { return TYPE; }
    }

    private MapChannel() {}
}
