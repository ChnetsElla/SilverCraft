package com.silvercraft.silvercraft;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

public class SilverArmorGlowFeature extends RenderLayer<AvatarRenderState, PlayerModel> {

    private static final Identifier GLOW_HUMANOID =
        Identifier.fromNamespaceAndPath("silvercraft", "textures/entity/equipment/humanoid/silver_glowmask.png");
    private static final Identifier GLOW_LEGGINGS =
        Identifier.fromNamespaceAndPath("silvercraft", "textures/entity/equipment/humanoid_leggings/silver_glowmask.png");

    private static final int FULL_BRIGHT_LIGHT = 15728880;
    private static final int GLOW_TINT = 0xFFFFFFFF;
    /** 发光层绘制顺序：需大于本体盔甲各层（原版 dye 层从 order=1 递增），
     *  保证同深度重合时发光层在其之后绘制（LEQUAL 通过）从而可见 */
    private static final int GLOW_RENDER_ORDER = 1000;

    private final ArmorModelSet<HumanoidModel<AvatarRenderState>> armorModels;

    public SilverArmorGlowFeature(RenderLayerParent<AvatarRenderState, PlayerModel> renderer,
                                  ArmorModelSet<HumanoidModel<AvatarRenderState>> armorModels) {
        super(renderer);
        this.armorModels = armorModels;
    }

    /**
     * 与原版盔甲层（HumanoidArmorLayer）完全同路径渲染：
     * - 不做任何 poseStack 缩放：发光层与本体盔甲共用同一套 armor mesh
     *   （PLAYER_ARMOR 按槽位 bake，护腿为 inner 贴身变形、其余为 outer 变形），
     *   完全重合提交即可（深度 LEQUAL，后提交的发光层可见）。
     *   此前的 scale(1.02) 以脚底为原点缩放会让腿部 pivot（髋部）整体上移外移，
     *   形成无论怎么调系数都无法贴合的固定错位——发光腿"浮"在护腿外面。
     * - 渲染顺序对齐原版：胸甲 → 护腿 → 靴子 → 头盔。
     */
    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int lightCoords, AvatarRenderState state, float yRot, float xRot) {
        if (!SilverGlowState.isGlowing(state.id)) return;

        if (state.chestEquipment.is(SilverGlowAura.SILVER_ARMORS)) {
            submitGlow(poseStack, submitNodeCollector, armorModels.chest(), GLOW_HUMANOID, state);
        }
        if (state.legsEquipment.is(SilverGlowAura.SILVER_ARMORS)) {
            submitGlow(poseStack, submitNodeCollector, armorModels.legs(), GLOW_LEGGINGS, state);
        }
        if (state.feetEquipment.is(SilverGlowAura.SILVER_ARMORS)) {
            submitGlow(poseStack, submitNodeCollector, armorModels.feet(), GLOW_HUMANOID, state);
        }
        if (state.headEquipment.is(SilverGlowAura.SILVER_ARMORS)) {
            submitGlow(poseStack, submitNodeCollector, armorModels.head(), GLOW_HUMANOID, state);
        }
    }

    private void submitGlow(PoseStack poseStack, SubmitNodeCollector submitNodeCollector,
                            HumanoidModel<AvatarRenderState> model, Identifier texture, AvatarRenderState state) {
        submitNodeCollector.order(GLOW_RENDER_ORDER).submitModel(
            model, state, poseStack,
            RenderTypes.armorCutoutNoCull(texture),
            FULL_BRIGHT_LIGHT, OverlayTexture.NO_OVERLAY,
            GLOW_TINT, null, state.outlineColor
        );
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void register() {
        LivingEntityRenderLayerRegistrationCallback.EVENT.register((entityType, entityRenderer, registrationHelper, context) -> {
            if (entityRenderer instanceof AvatarRenderer<?> avatarRenderer) {
                // 与原版盔甲层同源：PLAYER_ARMOR 按槽位 bake（护腿=inner 贴身 mesh，其余=outer mesh），
                // 并用 PlayerModel 包装（setupAnim 行为与原版盔甲层一致）
                ArmorModelSet<HumanoidModel<AvatarRenderState>> armorModels = ModelLayers.PLAYER_ARMOR.map(
                    layerLocation -> new PlayerModel(context.getModelSet().bakeLayer(layerLocation), false)
                );
                registrationHelper.register((RenderLayer) new SilverArmorGlowFeature((AvatarRenderer) avatarRenderer, armorModels));
            }
        });
    }
}
