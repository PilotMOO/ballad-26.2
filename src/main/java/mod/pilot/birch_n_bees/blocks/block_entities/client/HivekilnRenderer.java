package mod.pilot.birch_n_bees.blocks.block_entities.client;

import com.geckolib.GeckoLibConstants;
import com.geckolib.animation.state.BoneSnapshot;
import com.geckolib.cache.model.BakedGeoModel;
import com.geckolib.cache.model.GeoBone;
import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.model.GeoModel;
import com.geckolib.renderer.GeoBlockRenderer;
import com.geckolib.renderer.base.*;
import com.geckolib.renderer.layer.GeoRenderLayer;
import com.geckolib.util.RenderUtil;
import com.google.common.reflect.TypeToken;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import mod.pilot.birch_n_bees.ABOBAB;
import mod.pilot.birch_n_bees.blocks.BirchBlocks;
import mod.pilot.birch_n_bees.blocks.block_entities.HivekilnBlockEntity;
import mod.pilot.birch_n_bees.blocks.unique.HivekilnBlock;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.function.BiConsumer;

public class HivekilnRenderer extends GeoBlockRenderer<HivekilnBlockEntity, HivekilnRenderer.RenderState> {
    public static final DataTicket<Integer> FUEL = DataTicket.create("hivekiln_fuel", new TypeToken<>() {});
    public static final DataTicket<Boolean> LIT = DataTicket.create("hivekiln_lit", new TypeToken<>() {});
    public static final DataTicket<Integer> BURNT = DataTicket.create("hivekiln_burnt", new TypeToken<>() {});

    public final ItemModelResolver itemModelResolver;
    public HivekilnRenderer(BlockEntityRendererProvider.Context context) {
        super(context, new Model());
        withRenderLayer(new HeldItemRenderLayer<>(context, this));
        itemModelResolver = context.itemModelResolver();
    }

    @Override
    public void addRenderData(@NonNull HivekilnBlockEntity animatable, @Nullable Void relatedObject,
                              RenderState renderState, float partialTick) {
        BlockEntityRenderState.extractBase(animatable, renderState, null);
        renderState.itemRenderState = new ItemStackRenderState();
        itemModelResolver.updateForTopItem(renderState.itemRenderState,
                (renderState.itemStack = animatable.heldStack), ItemDisplayContext.FIXED,
                animatable.getLevel(), null, (renderState.seed = (int)animatable.getBlockPos().asLong()));
        renderState.facing = animatable.getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        renderState.random = animatable.getLevel().getRandom();
        renderState.shake = animatable.shake;
        renderState.lastShake = animatable.lastShake;
        BlockState bState = animatable.getLevel().getBlockState(animatable.getBlockPos());
        if (bState.is(BirchBlocks.HIVEKILN)) {
            renderState.addGeckolibData(FUEL, bState.getValue(HivekilnBlock.FUEL));
            renderState.addGeckolibData(LIT, bState.getValue(HivekilnBlock.LIT));
            renderState.addGeckolibData(BURNT, bState.getValue(HivekilnBlock.BURNT));
        }
    }

    @Override
    public @NonNull RenderState createRenderState() {
        return new RenderState();
    }

    public static class RenderState extends BlockEntityRenderState{
        public ItemStackRenderState itemRenderState;
        public ItemStack itemStack;
        public Direction facing;
        public int seed;
        public RandomSource random;
        public int shake = 0;
        public int lastShake = 0;
        public RenderState() {
            itemRenderState = new ItemStackRenderState();
            itemStack = ItemStack.EMPTY;
            facing = Direction.NORTH;
        }
    }

    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    public static final int shakeScalar = 2;
    private static float getRotForShakeValue(int shake){
        int scalar = shake / shakeScalar;
        float rot = 2.5f, max = (rot * scalar) * (((scalar % 2) * 2) - 1);
        int cycle = shake % (shakeScalar * 2);
        return max + (((-max) - max) * (cycle / (shakeScalar * 4f)));
    }
    private static float lerpBetween(float a, float b, float partial){
        return a + ((b - a) * partial);
    }

    @Override
    public void adjustModelBonesForRender(RenderPassInfo<RenderState> renderPassInfo, BoneSnapshots snapshots) {
        RenderState renderState = renderPassInfo.renderState();
        if (renderState.shake > 0){
            snapshots.get("kiln").ifPresent(kilnBone ->
                    kilnBone.setRotY((float)Math.toRadians(
                            lerpBetween(
                                    renderState.lastShake == -1 ? 0f : getRotForShakeValue(renderState.lastShake),
                                    getRotForShakeValue(renderState.shake),
                                    renderState.getPartialTick())))
            );
        }
        if (renderState.hasGeckolibData(FUEL)) {
            final int fuel = renderState.getGeckolibData(FUEL);
            snapshots.get("fuel_pile").ifPresent((fuelLayerBone) ->{
                if (fuel == 0){
                    fuelLayerBone.skipRender(true).skipChildrenRender(true);
                }
                else{
                    int fuelLevel = (fuel + 15) / 16;
                    BoneSnapshot level2 = snapshots.get("level2").orElse(null);
                    BoneSnapshot level3 = snapshots.get("level3").orElse(null);
                    if (fuelLevel < 3){
                        fuelLayerBone.setTranslateY(-1.99f);
                        if (level3 != null) level3.skipRender(true);

                        if (fuelLevel == 2) snapshots.get("smallCoal")
                                .ifPresent((coal) -> coal.setTranslateY(1f));
                        else if (level2 != null) level2.skipRender(true)
                                .skipChildrenRender(true);
                    }
                }
            });
        } else snapshots.get("fuel_pile").ifPresent(
                (f) -> f.skipRender(true).skipChildrenRender(true));
    }

    public static final String HIVE_BASE_BONE = "hive_base";
    public static class HeldItemRenderLayer<O> extends GeoRenderLayer<HivekilnBlockEntity, O, RenderState> {
        public static DataTicket<RenderData> HELD_ITEM_TICKET = DataTicket.create("held_item", new TypeToken<>(){});
        protected ItemModelResolver itemModelResolver;
        protected BlockModelResolver blockModelResolver;
        public HeldItemRenderLayer(BlockEntityRendererProvider.Context context,
                                   GeoRenderer<HivekilnBlockEntity, O, RenderState> renderer) {
            super(renderer);

            this.itemModelResolver = context.itemModelResolver();
            this.blockModelResolver = context.blockModelResolver();
        }


        //I might? need to update the contents data ticket thingy here but we might be okay?
        @Override
        public void addRenderData(HivekilnBlockEntity animatable, @Nullable O relatedObject,
                                  RenderState renderState, float partialTick) {
            renderState.addGeckolibData(HELD_ITEM_TICKET, RenderData.item(HIVE_BASE_BONE,
                    ItemDisplayContext.FIXED,
                    RenderUtil.createRenderStateForItem(
                            animatable.heldStack, itemModelResolver, ItemDisplayContext.FIXED
                    )));
        }

        @Override
        public void addPerBoneRender(RenderPassInfo<RenderState> renderPassInfo,
                                     BiConsumer<GeoBone, PerBoneRender<RenderState>> consumer) {
            if (!renderPassInfo.willRender())
                return;

            final RenderState renderState = renderPassInfo.renderState();
            final BakedGeoModel model = renderPassInfo.model();

            //Up-porting ItemInHandGeoLayer code and modifying as needed.
            // We don't need a for loop, we only render once
            if (renderState.hasGeckolibData(HELD_ITEM_TICKET)){
                RenderData itemData = renderState.getGeckolibData(HELD_ITEM_TICKET);
                if (itemData != null){
                    model.getBone(itemData.boneName())
                            .ifPresentOrElse(bone -> {
                                ItemStackRenderState modelState = itemData.modelState();
                                if (!modelState.isEmpty()) {
                                    consumer.accept(bone,
                                            (renderPassInfo1, bone2, renderTasks) -> {
                                        PoseStack poseStack = renderPassInfo1.poseStack();
                                        poseStack.pushPose();
                                        boolean burnt = (renderState.hasGeckolibData(BURNT)
                                                && renderState.getGeckolibData(BURNT) == HivekilnBlock.MAX_BURNT);
                                        poseStack.scale(0.75f, 0.75f, 0.75f);
                                        if (burnt){
                                            poseStack.translate(-0.25f, -0.125f, 0.25f);
                                            poseStack.mulPose(Axis.XP.rotationDegrees(-55f));
                                            poseStack.mulPose(Axis.YP.rotationDegrees(-12.5f));
                                            poseStack.mulPose(Axis.ZP.rotationDegrees(2.5f));
                                        }
                                        else {
                                            poseStack.translate(0, -0.25f, 0);
                                            float rotX = 90, rotZ = 0, rotY = 0;
                                            if (renderState.hasGeckolibData(FUEL)) {
                                                final int fuel = renderState.getGeckolibData(FUEL);
                                                int fuelLevel = (fuel + 15) / 16;
                                                if (fuelLevel > 0) {
                                                    rotX -= 12.5f;
                                                    rotZ = 2.5f;
                                                    rotY = 25f;
                                                    poseStack.translate(0, 0.1875f, 0);
                                                }
                                                if (fuelLevel > 1) {
                                                    rotX -= 15f;
                                                    rotY = 2.5f;
                                                    rotZ += 2.5f;
                                                    poseStack.translate(0, 0.125f, -0.125f);
                                                }
                                                if (fuelLevel > 2) poseStack.translate(0, 0.125f, 0);
                                                poseStack.mulPose(Axis.ZP.rotationDegrees(rotZ));
                                                poseStack.mulPose(Axis.YP.rotationDegrees(rotY));
                                            }
                                            poseStack.mulPose(Axis.XP.rotationDegrees(rotX));
                                        }
                                        submitItemStackRender(poseStack, renderState.itemRenderState,
                                                renderTasks, renderPassInfo.packedLight());
                                        poseStack.popPose();
                                    });
                                }
                            }, () -> GeckoLibConstants.LOGGER.error(
                                    "Unable to find bone for HeldItemRenderLayer: {}, skipping",
                                    itemData.boneName()));
                }
            }
        }

        //I dont gaf about rendering blocks so this has been lobotomized.
        public record RenderData(String boneName, ItemDisplayContext displayContext, ItemStackRenderState modelState) {
            public static RenderData item(String boneName, ItemDisplayContext displayContext, ItemStackRenderState modelState) {
                return new RenderData(boneName, displayContext, modelState);
            }
        }

        protected void submitItemStackRender(PoseStack poseStack, ItemStackRenderState stackState, SubmitNodeCollector renderTasks, int packedLight) {
            stackState.submit(poseStack, renderTasks, packedLight, OverlayTexture.NO_OVERLAY, 0);
        }

    }

    public static class Model extends GeoModel<HivekilnBlockEntity>{
        public static final Identifier MODEL = Identifier.fromNamespaceAndPath(ABOBAB.MOD_ID,
                "block/hivekiln/new");
        public static final Identifier BURNT_MODEL = Identifier.fromNamespaceAndPath(ABOBAB.MOD_ID,
                "block/hivekiln/burnt");

        public static final Identifier NEW_TEXTURE = Identifier.fromNamespaceAndPath(ABOBAB.MOD_ID,
                "textures/block/hivekiln/new.png");
        public static final Identifier RUNNING_TEXTURE = Identifier.fromNamespaceAndPath(ABOBAB.MOD_ID,
                "textures/block/hivekiln/running.png");
        public static final Identifier USED_TEXTURE = Identifier.fromNamespaceAndPath(ABOBAB.MOD_ID,
                "textures/block/hivekiln/used.png");
        public static final Identifier BURNT_TEXTURE = Identifier.fromNamespaceAndPath(ABOBAB.MOD_ID,
                "textures/block/hivekiln/burnt.png");

        public static final Identifier ANIMATION = Identifier.fromNamespaceAndPath(ABOBAB.MOD_ID,
                "block/hivekiln");

        @Override
        public Identifier getModelResource(GeoRenderState renderState) {
            int burnt = 0;
            if (renderState.hasGeckolibData(BURNT)) burnt = renderState.getGeckolibData(BURNT);
            return burnt == HivekilnBlock.MAX_BURNT ? BURNT_MODEL : MODEL;
        }

        @Override
        public Identifier getTextureResource(GeoRenderState renderState) {
            int burnt = 0;
            if (renderState.hasGeckolibData(BURNT)) burnt = renderState.getGeckolibData(BURNT);
            return Boolean.TRUE.equals(renderState.getGeckolibData(LIT)) ? RUNNING_TEXTURE
                    : burnt == 0 ? NEW_TEXTURE
                    : burnt == HivekilnBlock.MAX_BURNT ? BURNT_TEXTURE
                    : USED_TEXTURE;
        }

        @Override
        public Identifier getAnimationResource(HivekilnBlockEntity animatable) {
            return ANIMATION;
        }
    }
}
