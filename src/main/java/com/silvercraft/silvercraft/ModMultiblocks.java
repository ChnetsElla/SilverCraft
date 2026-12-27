package com.silvercraft.silvercraft;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;

/**
 * 多方块结构注册中心（风格同 ModEntities / ModBiomes）。
 *
 * 【新增多方块结构示例：银锻炉（3×3×3，银块外壳 + 中央控制器）】
 *
 * public static final MultiblockStructure SILVER_FORGE = register(
 *     MultiblockStructure.builder(SilverCraft.id("silver_forge"), 'C')  // 'C' = 锚点（控制器）
 *         .layer(                       // 底层（y=0）：一圈银块
 *             "SSS",
 *             "S S",
 *             "SSS")
 *         .layer(                       // 中层（y=1）：四角银柱 + 中央控制器
 *             "S S",
 *             "SCS",
 *             "S S")
 *         .layer(                       // 顶层（y=2）：封顶银块
 *             "SSS",
 *             "SSS",
 *             "SSS")
 *         .symbol('S', ModBlocks.SILVER_BLOCK)
 *         .symbol('C', ModBlocks.SILVER_LANTERN)  // 控制器方块（示例：银灯笼）
 *         .build());
 *
 * 之后在控制器方块的 BlockEntity 逻辑中检测成型：
 *   MultiblockStructure.MatchResult result = ModMultiblocks.SILVER_FORGE
 *       .findMatch(level, controllerPos);
 *   if (result != null) {
 *       // 成型：记录结构、开启多方块工作逻辑……
 *   }
 *
 * 说明：register 必须在 initialize() 之前完成字段初始化（静态字段天然满足），
 * 本类不依赖注册时机，findMatch 随时可用。
 */
public class ModMultiblocks {

    private static final Map<Identifier, MultiblockStructure> STRUCTURES = new LinkedHashMap<>();

    /** 注册多方块结构定义 */
    public static MultiblockStructure register(MultiblockStructure structure) {
        STRUCTURES.put(structure.id(), structure);
        return structure;
    }

    /** 按 id 获取结构定义 */
    public static MultiblockStructure get(Identifier id) {
        return STRUCTURES.get(id);
    }

    /** 全部已注册结构（只读视图） */
    public static Collection<MultiblockStructure> all() {
        return Collections.unmodifiableCollection(STRUCTURES.values());
    }

    /** 便捷检测：按 id 与锚点坐标尝试四向旋转成型 */
    public static MultiblockStructure.MatchResult findMatch(Identifier id, Level level, BlockPos anchorPos) {
        MultiblockStructure structure = STRUCTURES.get(id);
        return structure != null ? structure.findMatch(level, anchorPos) : null;
    }

    public static void initialize() {
        // 【示例】银锻炉：
        // public static final MultiblockStructure SILVER_FORGE = register(...);
        // 此处可做初始化校验或与 BlockEntity 联动的准备工作
    }
}
