package com.silvercraft.silvercraft;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;

import java.util.UUID;

/**
 * 摄魂镜的持久化数据（随实体存档）：主人 UUID + 到期世界时间。
 * 由 Fabric Data Attachment 挂在亡灵实体上，实体载入时恢复随从关系。
 */
public record CaptureData(UUID ownerId, long expiresAtGameTime) {

    public static final Codec<CaptureData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("owner").forGetter(CaptureData::ownerId),
            Codec.LONG.fieldOf("expires_at").forGetter(CaptureData::expiresAtGameTime)
    ).apply(instance, CaptureData::new));
}
