package dev.mcgogame;

import java.util.Comparator;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

public final class GoSpirit extends Entity {
    private static final EntityDataAccessor<Integer> KIND =
        SynchedEntityData.defineId(GoSpirit.class, EntityDataSerializers.INT);
    private static final int HINT_DISTANCE = 32;
    private GlobalPos anchor;
    private UUID owner;
    private boolean thinking;

    public GoSpirit(EntityType<?> type, Level world) {
        super(type, world);
        anchor = GlobalPos.of(world.dimension(), BlockPos.ZERO);
        setNoGravity(true);
        noPhysics = true;
    }

    GoSpirit(ServerPlayer summoner, BlockPos pos, GoSpiritKind kind) {
        this(McGo.SPIRIT, summoner.level());
        anchor = GlobalPos.of(summoner.level().dimension(), pos);
        owner = summoner.getUUID();
        entityData.set(KIND, kind.ordinal());
        snapTo(followPosition(summoner), summoner.getYRot(), 0);
    }

    public GoSpiritKind kind() { return GoSpiritKind.byId(entityData.get(KIND)); }

    static boolean requestNearby(ServerPlayer player, GoBoard board) {
        GoSpirit spirit = player.level().getEntitiesOfClass(GoSpirit.class, player.getBoundingBox().inflate(HINT_DISTANCE),
                candidate -> player.getUUID().equals(candidate.owner) && candidate.hasAnchor(player.level())
                    && candidate.distanceToSqr(player) <= HINT_DISTANCE * HINT_DISTANCE).stream()
            .min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
        if (spirit == null) return false;
        spirit.request(player, board);
        return true;
    }

    private void request(ServerPlayer player, GoBoard board) {
        if (thinking) {
            GoFurniture.message(player, "spirit_thinking", kind().title());
            return;
        }
        if (board.game().phase() == GoGame.Phase.FINISHED) {
            GoFurniture.message(player, "spirit_finished");
            return;
        }
        var world = player.level();
        var snapshot = board.game().kifu();
        GoFurniture.message(player, "spirit_thinking", kind().title());
        thinking = true;
        GoRobotAi.requestSpiritHint(board.game(), snapshot).thenAccept(point -> world.getServer().execute(() -> {
            thinking = false;
            if (world.getPlayerByUUID(owner) != player || player.isRemoved() || !hasAnchor(world)
                || board.isRemoved()) return;
            if (!snapshot.equals(board.game().kifu())) {
                GoFurniture.message(player, "spirit_changed");
                return;
            }
            if (point == GoKataGo.UNAVAILABLE) {
                GoFurniture.message(player, "spirit_unavailable");
            } else if (point < 0) {
                GoFurniture.message(player, "spirit_pass");
            } else {
                int color = board.game().turn();
                if (!board.game().preview(point, (byte) color, color).accepted()) {
                    GoFurniture.message(player, "spirit_no_point");
                    return;
                }
                if (ServerPlayNetworking.canSend(player, GoSpiritHint.TYPE)) {
                    ServerPlayNetworking.send(player, new GoSpiritHint(board.getBlockPos(), point, kind().ordinal()));
                }
            }
        }));
    }

    private boolean hasAnchor(ServerLevel world) {
        ServerLevel home = world.getServer().getLevel(anchor.dimension());
        return !isRemoved() && home != null && (!home.isLoaded(anchor.pos())
            || home.getBlockEntity(anchor.pos()) instanceof GoSpiritBoard board && board.hasSpirit(getUUID()));
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel world)) return;
        if (owner == null || !hasAnchor(world)) {
            discard();
            return;
        }
        ServerPlayer summoner = world.getServer().getPlayerList().getPlayer(owner);
        if (summoner == null || !summoner.isAlive()) {
            setInvisible(true);
            return;
        }
        setInvisible(false);
        Vec3 target = followPosition(summoner);
        if (summoner.level() != world) {
            teleport(new TeleportTransition(summoner.level(), target, Vec3.ZERO, summoner.getYRot(), 0,
                TeleportTransition.DO_NOTHING));
        } else if (distanceToSqr(target) > 8 * 8) {
            snapTo(target, summoner.getYRot(), 0);
        } else {
            setPos(position().lerp(target, .38));
        }
    }

    private Vec3 followPosition(ServerPlayer summoner) {
        Vec3 forward = Vec3.directionFromRotation(0, summoner.getYRot());
        Vec3 right = new Vec3(-forward.z, 0, forward.x);
        return switch (kind()) {
            case SAI -> summoner.position().subtract(forward.scale(1.75)).add(0, 1.18, 0);
            case CHU_YING -> summoner.position().subtract(forward.scale(1.60)).add(right.scale(-2.32)).add(0, .43, 0);
            case KE_JIE -> summoner.position().subtract(forward.scale(1.54)).add(right.scale(2.30)).add(0, .40, 0);
        };
    }

    @Override
    public boolean hurtServer(ServerLevel world, DamageSource source, float amount) { return false; }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) { data.define(KIND, 0); }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        entityData.set(KIND, input.getIntOr("kind", 0));
        anchor = input.read("home", GlobalPos.CODEC)
            .orElseGet(() -> GlobalPos.of(level().dimension(), BlockPos.of(input.getLongOr("anchor", 0))));
        owner = input.read("owner", UUIDUtil.CODEC).orElse(null);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        output.putInt("kind", kind().ordinal());
        output.store("home", GlobalPos.CODEC, anchor);
        if (owner != null) output.store("owner", UUIDUtil.CODEC, owner);
    }
}
