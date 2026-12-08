package dev.mcgogame;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

public final class GoSeat extends Entity {
    private static final EntityDataAccessor<BlockPos> BOARD =
        SynchedEntityData.defineId(GoSeat.class, EntityDataSerializers.BLOCK_POS);

    public GoSeat(EntityType<?> type, Level world) {
        super(type, world);
        setNoGravity(true);
        setInvulnerable(true);
    }

    public GoSeat(Level world, BlockPos board, Vec3 feet) {
        this(McGo.SEAT, world);
        entityData.set(BOARD, board);
        setPos(feet);
    }

    public BlockPos board() {
        return entityData.get(BOARD);
    }

    static boolean isAvailable(net.minecraft.server.level.ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).is(McGo.CUSHION)
            && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
            && level.getEntitiesOfClass(GoSeat.class, new net.minecraft.world.phys.AABB(pos),
                seat -> seat.board().equals(pos) && seat.isVehicle()).isEmpty();
    }

    public static boolean sit(net.minecraft.world.entity.LivingEntity rider, BlockPos pos) {
        if (!(rider.level() instanceof net.minecraft.server.level.ServerLevel level)
            || rider.isPassenger() || !isAvailable(level, pos)) return false;
        GoSeat seat = new GoSeat(level, pos, Vec3.atBottomCenterOf(pos).add(0, 5 / 16.0, 0));
        if (level.addFreshEntity(seat) && rider.startRiding(seat, true, false)) return true;
        seat.discard();
        return false;
    }

    @Override
    public Vec3 getPassengerRidingPosition(Entity passenger) {
        // Vanilla subtracts the passenger's vehicle attachment when positioning the rider.
        return position().add(passenger.getVehicleAttachmentPoint(this));
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide() && (!isVehicle() || !level().getBlockState(board()).is(McGo.CUSHION))) {
            discard();
        }
    }

    @Override
    public Vec3 getDismountLocationForPassenger(net.minecraft.world.entity.LivingEntity passenger) {
        return position();
    }

    @Override
    public boolean hurtServer(net.minecraft.server.level.ServerLevel world, net.minecraft.world.damagesource.DamageSource source, float amount) {
        return false;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        data.define(BOARD, BlockPos.ZERO);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        entityData.set(BOARD, BlockPos.of(input.getLongOr("board", 0)));
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        output.putLong("board", board().asLong());
    }
}
