package mod.pilot.birch_n_bees.blocks.unique;

import com.mojang.serialization.MapCodec;
import mod.pilot.birch_n_bees.blocks.block_entities.HivekilnBlockEntity;
import mod.pilot.birch_n_bees.util.BirchTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

public class HivekilnBlock extends HorizontalDirectionalBlock implements EntityBlock, SimpleWaterloggedBlock {
    public static MapCodec<HivekilnBlock> SHRIMPLE_CODEC = simpleCodec(HivekilnBlock::new);
    public static final BooleanProperty OPEN = BooleanProperty.create("open");
    public static final int MAX_FUEL = 48;
    public static final IntegerProperty FUEL = IntegerProperty.create("fuel", 0, MAX_FUEL);
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    public static final int MAX_BURNT = 4, BURN_CHANCE_THRESHOLD = MAX_BURNT - 1;
    public static final double BURN_CHANCE = 0.5d;
    public static final IntegerProperty BURNT = IntegerProperty.create("burnt", 0, MAX_BURNT);
    public static boolean isFullyBurnt(BlockState state){
        return state.getValue(BURNT) >= MAX_BURNT;
    }

    @Override
    protected @NonNull MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return SHRIMPLE_CODEC;
    }

    public HivekilnBlock(Properties properties) {
        super(properties.destroyTime(1.5f)
                .noOcclusion()
                .sound(SoundType.MUD_BRICKS));
        registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH)
                .setValue(BlockStateProperties.WATERLOGGED, false)
                .setValue(OPEN, false)
                .setValue(FUEL, 0)
                .setValue(LIT, false)
                .setValue(BURNT, 0));
    }
    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, BlockStateProperties.WATERLOGGED, OPEN, FUEL, LIT, BURNT);
    }

    private static final int shakeDuration = 8;
    void denyWithShake(Level level, BlockPos bPos){
        if (level.isClientSide() && level.getBlockEntity(bPos) instanceof HivekilnBlockEntity hivekiln){
            hivekiln.setShake(shakeDuration);
            level.playLocalSound(bPos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 0.5f, 0.75f, false);
        }
    }
    public static void incBurnt(Level level, BlockState state, BlockPos bPos){
        setKilnBurnStateAfterUse(level, state, bPos, state.getValue(BURNT) + 1);
    }
    public static void setKilnBurnStateAfterUse(Level level, BlockState state, BlockPos bPos, int newBurntValue){
        int clamped = newBurntValue;
        if (clamped > MAX_BURNT) clamped = MAX_BURNT;
        else if (clamped < 0) clamped = 0;
        BlockState newState = state.setValue(BURNT, clamped)
                .setValue(FUEL, 0)
                .setValue(LIT, false)
                .setValue(OPEN, false);
        level.setBlock(bPos, newState, 3);
    }
    //ACTUAL LOGIC
    @Override
    protected InteractionResult useItemOn(ItemStack itemStack, BlockState state, Level level,
                                          BlockPos pos, Player player, InteractionHand hand,
                                          BlockHitResult hitResult) {
        if (player.isSecondaryUseActive() && !(isFullyBurnt(state))) {
            if (state.getValue(LIT)){
                player.sendOverlayMessage(Component.translatable("birch_n_bees.message.hivekiln_too_hot_to_open"));
                if (level instanceof ServerLevel server) player.hurtServer(server, player.damageSources().onFire(), 1);
            }
            else {
                level.setBlock(pos, state.setValue(OPEN, !state.getValue(OPEN)), 3);
                return InteractionResult.SUCCESS;
            }
        } else if (itemStack.isEmpty()
                && !(level.isClientSide())
                && level.getBlockEntity(pos) instanceof HivekilnBlockEntity hivekiln
                && !(hivekiln.heldStack.isEmpty())
                && !(state.getValue(LIT))
                && (state.getValue(OPEN) || isFullyBurnt(state))){
            double x = pos.getX() + 0.5, y = pos.getY() + 0.5, z = pos.getZ() + 0.5;
            Direction facing = state.getValue(FACING);
            int stepX = facing.getStepX(), stepZ = facing.getStepZ();
            if (isFullyBurnt(state)) {
                x += (stepX != 0 ? -0.175d * stepX : 0.175 * stepZ);
                z += (stepZ != 0 ? -0.175d * stepZ : -0.175 * stepX);
            } else {
                x += (stepX != 0 ? -0.175d * stepX : -0.175 * stepZ);
                y += 0.6;
                z += (stepZ != 0 ? -0.175d * stepZ : 0.175 * stepX);
            }
            ItemEntity entity = new ItemEntity(level, x, y, z,
                    hivekiln.heldStack.copy(),
                    0, 0.25, 0);
            hivekiln.updateItemStack(ItemStack.EMPTY, (ServerLevel)level, null);
            level.addFreshEntity(entity);
            level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1f, 0.6f);
            return InteractionResult.SUCCESS_SERVER;
        }
        if (itemStack.is(BirchTags.Items.CAN_IGNITE) && !(state.getValue(LIT)) && !(isFullyBurnt(state))){
            if (level.getBlockEntity(pos) instanceof HivekilnBlockEntity hivekiln){
                if (state.getValue(BlockStateProperties.WATERLOGGED) || level.isRainingAt(pos)){
                    player.sendOverlayMessage(Component.translatable("birch_n_bees.message.hivekiln_wet"));
                    denyWithShake(level, pos);
                    return InteractionResult.SUCCESS;
                }
                if (hivekiln.lazyRecipe.get() == null) {
                    player.sendOverlayMessage(Component.translatable("birch_n_bees.message.hivekiln_nothing_to_cook"));
                    denyWithShake(level, pos);
                    return InteractionResult.SUCCESS;
                }
                if (state.getValue(FUEL) < MAX_FUEL){
                    player.sendOverlayMessage(
                            Component.translatable("birch_n_bees.message.hivekiln_not_enough_fuel")
                                    .append(Component.translatable("birch_n_bees.message.hivekiln_fuel_format1")
                                            .append(state.getValue(FUEL).toString())
                                            .append(Component.translatable("birch_n_bees.message.hivekiln_fuel_format2"))
                                            .append(String.valueOf(MAX_FUEL))
                                            .append(Component.translatable("birch_n_bees.message.hivekiln_fuel_format3")))
                    );
                    denyWithShake(level, pos);
                    return InteractionResult.SUCCESS;
                }
                if (state.getValue(OPEN)){
                    player.sendOverlayMessage(Component.translatable("birch_n_bees.message.hivekiln_close_first"));
                    denyWithShake(level, pos);
                    return InteractionResult.SUCCESS;
                }
                if (state.is(this) && !state.getValue(LIT)){
                    if (level instanceof ServerLevel server){
                        Direction facing = state.getValue(FACING);
                        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
                        server.sendParticles(ParticleTypes.FLAME,
                                x + 0.5 + (0.6 * facing.getStepX()),
                                y + 0.2,
                                z + 0.5 + (0.6 * facing.getStepZ()),
                                6, 0.1d, 0.1d, 0.1d, 0.05d);
                        server.sendParticles(ParticleTypes.SMOKE,
                                x + 0.5 + (0.6 * facing.getStepX()),
                                y + 0.25,
                                z + 0.5 + (0.6 * facing.getStepZ()),
                                4, 0.05d, 0.05d, 0.05d, 0.025d);
                        server.playSound(null, x + 0.5, y + 0.5, z + 0.5,
                                SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 1.25f, 0.5f);
                    }
                    level.setBlock(pos, state.setValue(LIT, true), 3);
                    if (!(itemStack.is(BirchTags.Items.CAN_IGNITE_NO_DAMAGE))) {
                        if (itemStack.isDamageableItem()) itemStack.hurtAndBreak(1, player, hand);
                        else itemStack.shrink(1);
                    }
                    return InteractionResult.CONSUME;
                }
            }
        }
        return InteractionResult.TRY_WITH_EMPTY_HAND;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(LIT)) return;

        double x = pos.getX() + 0.5, y = pos.getY() + 0.5, z = pos.getZ() + 0.5;
        Direction facing = state.getValue(FACING);
        int stepX = facing.getStepX(), stepZ = facing.getStepZ();
        if (random.nextDouble() < 0.075d){
            //Trap door smoke
            int count = random.nextInt(1, 4);
            for (int i = 0; i < count; i++) level.addParticle(ParticleTypes.SMOKE,
                    x + (stepX != 0 ? -0.25d * stepX : -0.25 * stepZ),
                    y + 0.6,
                    z + (stepZ != 0 ? -0.25d * stepZ : 0.25 * stepX),
                    random.nextGaussian() * 0.025,
                    0.05 + (random.nextDouble() * 0.05),
                    random.nextGaussian() * 0.025);
        }
        if (random.nextDouble() < 0.15d){
            //chimney smoke
            int count = random.nextInt(2, 6);
            for (int i = 0; i < count; i++) level.addParticle(ParticleTypes.LARGE_SMOKE,
                    x + (stepX != 0 ? -0.2d * stepX : 0.6 * stepZ),
                    y + 1.1,
                    z + (stepZ != 0 ? -0.2d * stepZ : -0.6 * stepX),
                    stepZ != 0 ? random.nextDouble() * 0.075 * stepZ : random.nextGaussian() * 0.05,
                    0.05 + (random.nextDouble() * 0.075),
                    stepX != 0 ? random.nextDouble() * -0.075 * stepX : random.nextGaussian() * 0.05);
            level.playLocalSound(pos, SoundEvents.SMOKER_SMOKE, SoundSource.BLOCKS,
                    0.75f + (random.nextFloat() * 0.75f), 0.75f + (random.nextFloat() * 0.25f), true);
        }
        if (random.nextDouble() < 0.05d){
            //front face lava
            int count = random.nextInt(2, 5);
            for (int i = 0; i < count; i++) level.addParticle(ParticleTypes.LAVA,
                    x + (stepX * 0.55d),
                    y - 0.3d + (random.nextDouble() * 0.1),
                    z + (stepZ * 0.55d),
                    stepX == 0 ? random.nextGaussian() * 0.025 : random.nextDouble() * 0.025 * stepX,
                    random.nextDouble() * 0.1,
                    stepZ == 0 ? random.nextGaussian() * 0.025 : random.nextDouble() * 0.025 * stepZ);
            level.playLocalSound(pos, SoundEvents.FURNACE_FIRE_CRACKLE, SoundSource.BLOCKS,
                    0.75f + (random.nextFloat() * 0.75f), 0.75f + (random.nextFloat() * 0.25f), true);

        }
        super.animateTick(state, level, pos, random);
    }

    @Override
    public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
        return state.getValue(LIT) ? 15 : 0;
    }

    //BLOCK ENTITY AND MISC LOGIC
    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos blockPos, BlockState blockState) {
        return new HivekilnBlockEntity(blockPos, blockState);
    }

    @Override
    public @Nullable <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState blockState, BlockEntityType<T> type) {
        if (level instanceof ServerLevel server)
            return (innerLevel, pos, state, entity) ->
                    HivekilnBlockEntity.serverTick(server, pos, state, (HivekilnBlockEntity)entity);
        else return (innerLevel, pos, state, entity) ->
                HivekilnBlockEntity.clientTick(level, pos, state, (HivekilnBlockEntity)entity);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    public static final VoxelShape SHAPE = Shapes.box(-0.0625, 0.0D, -0.0625,
            1.0625, 1.0625, 1.0625);
    public static final VoxelShape BURNT_SHAPE = Shapes.box(-0.0625, 0.0D, -0.0625,
            1.0625, 0.5, 1.0625);
    @Override
    protected @NonNull VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return isFullyBurnt(state) ? BURNT_SHAPE : SHAPE;
    }
    @Override
    protected @NonNull VoxelShape getInteractionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return isFullyBurnt(state) ? BURNT_SHAPE : SHAPE;
    }
    @Override
    protected @NonNull VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return isFullyBurnt(state) ? BURNT_SHAPE : SHAPE;
    }
}
