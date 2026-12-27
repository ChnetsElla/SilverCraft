package com.silvercraft.silvercraft;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.BaseAshSmokeParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.RandomSource;

/**
 * 摄魂镜的"魂火"粒子（自 1.21.11 的 sm_soul_wisp_01~07 七帧动画移植）：
 * - 贴图 7 帧按粒子生命周期依次切换（见 particles/soul_wisp.json）；
 * - 尺寸随动画同步呼吸变化；
 * - 从被摄魂亡灵位置飞向摄魂镜持有者（速度由服务端定向发射）。
 */
public class SoulWispParticle extends BaseAshSmokeParticle {

    /** 每个粒子带一点随机相位，让群粒子不至于整齐划一 */
    private final float phaseVariation;

    protected SoulWispParticle(ClientLevel level, double x, double y, double z,
                               double xSpeed, double ySpeed, double zSpeed,
                               float scale, SpriteSet sprites) {
        super(level, x, y, z,
                0.0F, 0.0F, 0.0F,       // 颜色基色（白）
                xSpeed, ySpeed, zSpeed, // 定向初速度：亡灵 → 持镜者
                scale,
                sprites,
                1.0F,                    // 亮度增益
                20,                      // lifetime：1 秒飞行
                0.0F,                    // 灰度衰减起始
                false);                  // 不按原版烟灰逻辑tick
        // 基类构造器会把 rCol/gCol/bCol 设为 random.nextFloat() * 亮度增益，
        // 导致每个粒子随机变暗甚至全黑；魂火应保持贴图原色，这里强制重置为白色。
        this.rCol = 1.0F;
        this.gCol = 1.0F;
        this.bCol = 1.0F;
        this.phaseVariation = this.random.nextFloat() * (float) (Math.PI * 2);
    }

    /**
     * 基类默认返回 OPAQUE（不透明层），透明背景会被当实心处理；
     * 魂火贴图带 alpha 通道，必须走半透明层才能正确混合。
     */
    @Override
    public SingleQuadParticle.Layer getLayer() {
        return SingleQuadParticle.Layer.TRANSLUCENT;
    }

    @Override
    public void tick() {
        super.tick();

        // 尺寸动画：前 60% 生命周期鼓到最大，之后缩到 0（消散）
        float progress = (float) this.age / (float) this.lifetime;
        float size;
        if (progress < 0.6F) {
            size = 0.10F + 0.25F * (progress / 0.6F);
        } else {
            size = 0.35F * (1.0F - (progress - 0.6F) / 0.4F);
        }
        this.quadSize = size;

        // 轻微螺旋漂移，让轨迹更像"被吸走"
        double phase = this.age * 0.5F + this.phaseVariation;
        this.xd += Math.cos(phase) * 0.002;
        this.yd += Math.sin(phase * 0.7) * 0.002;
        this.zd += Math.sin(phase) * 0.002;
    }

    @Override
    public int getLightCoords(float partialTick) {
        // 魂火自带发光：无视环境光，黑暗中也保持全亮
        return 15728880;
    }

    @Override
    public void setSpriteFromAge(SpriteSet spriteSet) {
        if (!this.removed) {
            // SpriteSet.get(age, lifetime)：按生命周期在 7 帧贴图间均匀推进
            this.setSprite(spriteSet.get(this.age, this.lifetime));
        }
    }

    public static class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level,
                                       double x, double y, double z,
                                       double xSpeed, double ySpeed, double zSpeed,
                                       RandomSource random) {
            return new SoulWispParticle(level, x, y, z, xSpeed, ySpeed, zSpeed, 1.0F, this.sprites);
        }
    }
}
