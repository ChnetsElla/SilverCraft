package com.silvercraft.silvercraft;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 多方块结构定义（multiblock）：用字符画描述结构布局，支持四向水平旋转成型检测。
 *
 * 【pattern 约定】
 * - 按"层"添加，自下而上（第 0 层为最底层）；
 * - 每层由若干行字符串组成，字符串中每个字符代表一列（列 = X，行 = Z）；
 * - 空格 ' ' 表示"该位置任意方块，不参与校验"；
 * - 其余字符必须在 symbols 中注册匹配规则（block / tag / 自定义谓词）；
 * - anchor 符号标记结构锚点（通常是控制器方块），成型检测以锚点世界坐标为基准，
 *   因此锚点字符同样需要注册 symbol。
 *
 * 【使用方式】
 * 在 ModMultiblocks 中定义并注册结构，随后在控制器方块的 BlockEntity 逻辑中
 * （如 tick 或玩家交互时）调用 findMatch 检测成型，例如：
 *
 *   MultiblockStructure.MatchResult result = ModMultiblocks.SILVER_FORGE
 *       .findMatch(level, controllerPos);
 *   if (result != null) {
 *       // 成型：记录结构、开启多方块工作逻辑……
 *   }
 */
public final class MultiblockStructure {

    private final Identifier id;
    private final List<String[]> layers;
    private final Map<Character, Predicate<BlockState>> symbols;
    private final char anchorSymbol;
    private final int width;   // X（列）
    private final int height;  // Y（层）
    private final int depth;   // Z（行）
    private final BlockPos anchorOffset; // 锚点在结构内的坐标

    private MultiblockStructure(Builder builder) {
        this.id = builder.id;
        this.layers = List.copyOf(builder.layers);
        this.symbols = Map.copyOf(builder.symbols);
        this.anchorSymbol = builder.anchorSymbol;

        this.height = this.layers.size();
        this.depth = this.layers.get(0).length;
        int w = 0;
        for (String[] layer : this.layers) {
            for (String row : layer) {
                w = Math.max(w, row.length());
            }
        }
        this.width = w;

        BlockPos anchor = null;
        for (int y = 0; y < this.height; y++) {
            for (int z = 0; z < this.layers.get(y).length; z++) {
                String row = this.layers.get(y)[z];
                for (int x = 0; x < row.length(); x++) {
                    if (row.charAt(x) == this.anchorSymbol) {
                        anchor = new BlockPos(x, y, z);
                    }
                }
            }
        }
        if (anchor == null) {
            throw new IllegalStateException("多方块结构 " + this.id + " 缺少锚点符号 '" + this.anchorSymbol + "'");
        }
        this.anchorOffset = anchor;
    }

    public Identifier id() {
        return this.id;
    }

    public int width() {
        return this.width;
    }

    public int height() {
        return this.height;
    }

    public int depth() {
        return this.depth;
    }

    // ---------- 成型检测 ----------

    /**
     * 匹配结果：结构世界原点（pattern 内 0,0,0 的落点）、旋转序号（0~3）与全部组成方块。
     * 遍历组成方块时用 {@code result.blocks()} 搭配 {@code level.getBlockState(pos)}。
     */
    public record MatchResult(BlockPos origin, int rotation, List<BlockPos> blocks) {
    }

    /**
     * 以锚点世界坐标为基准，依次尝试 0°/90°/180°/270° 四个水平旋转，
     * 返回第一个匹配的结果；完全不成型返回 null。
     */
    public MatchResult findMatch(Level level, BlockPos anchorPos) {
        for (int rotation = 0; rotation < 4; rotation++) {
            MatchResult result = tryMatch(level, anchorPos, rotation);
            if (result != null) {
                return result;
            }
        }
        return null;
    }

    /** 只按指定旋转检测（rotation: 0~3，对应水平顺时针 90° × rotation） */
    public MatchResult tryMatch(Level level, BlockPos anchorPos, int rotation) {
        BlockPos origin = anchorPos.subtract(rotate(this.anchorOffset, rotation));
        List<BlockPos> blocks = new ArrayList<>();

        for (int y = 0; y < this.height; y++) {
            String[] layer = this.layers.get(y);
            for (int z = 0; z < layer.length; z++) {
                String row = layer[z];
                for (int x = 0; x < row.length(); x++) {
                    char symbol = row.charAt(x);
                    if (symbol == ' ') {
                        continue; // 空格：任意方块，不校验
                    }
                    Predicate<BlockState> test = this.symbols.get(symbol);
                    if (test == null) {
                        return null; // 未注册符号：视为不匹配
                    }
                    BlockPos pos = origin.offset(rotate(new BlockPos(x, y, z), rotation));
                    if (!test.test(level.getBlockState(pos))) {
                        return null;
                    }
                    blocks.add(pos);
                }
            }
        }
        return new MatchResult(origin, rotation, blocks);
    }

    /**
     * 水平旋转（绕 Y 轴顺时针 90° × rotation）：
     * r0: (dx, dz) → ( dx,  dz)
     * r1: (dx, dz) → (-dz,  dx)
     * r2: (dx, dz) → (-dx, -dz)
     * r3: (dx, dz) → ( dz, -dx)
     */
    private static BlockPos rotate(BlockPos offset, int rotation) {
        int dx = offset.getX();
        int dy = offset.getY();
        int dz = offset.getZ();
        return switch (rotation & 3) {
            case 1 -> new BlockPos(-dz, dy, dx);
            case 2 -> new BlockPos(-dx, dy, -dz);
            case 3 -> new BlockPos(dz, dy, -dx);
            default -> new BlockPos(dx, dy, dz);
        };
    }

    // ---------- 构建器 ----------

    public static Builder builder(Identifier id, char anchorSymbol) {
        return new Builder(id, anchorSymbol);
    }

    public static final class Builder {
        private final Identifier id;
        private final char anchorSymbol;
        private final List<String[]> layers = new ArrayList<>();
        private final Map<Character, Predicate<BlockState>> symbols = new LinkedHashMap<>();

        private Builder(Identifier id, char anchorSymbol) {
            this.id = id;
            this.anchorSymbol = anchorSymbol;
        }

        /** 添加一层（自下而上），每行字符串中一个字符代表一列 */
        public Builder layer(String... rows) {
            if (rows.length == 0) {
                throw new IllegalStateException("多方块结构 " + this.id + " 的层不能为空");
            }
            this.layers.add(rows.clone());
            return this;
        }

        /** 符号匹配：指定方块（匹配任意方块状态） */
        public Builder symbol(char c, Block block) {
            this.symbols.put(c, state -> state.is(block));
            return this;
        }

        /** 符号匹配：方块标签 */
        public Builder symbol(char c, TagKey<Block> tag) {
            this.symbols.put(c, state -> state.is(tag));
            return this;
        }

        /** 符号匹配：自定义谓词（可用于校验方块状态属性，如朝向） */
        public Builder symbol(char c, Predicate<BlockState> test) {
            this.symbols.put(c, test);
            return this;
        }

        public MultiblockStructure build() {
            if (this.layers.isEmpty()) {
                throw new IllegalStateException("多方块结构 " + this.id + " 未定义任何层");
            }
            if (!this.symbols.containsKey(this.anchorSymbol)) {
                throw new IllegalStateException("多方块结构 " + this.id
                    + " 的锚点符号 '" + this.anchorSymbol + "' 也需要注册 symbol 匹配规则");
            }
            // 校验：所有非空格字符都已注册
            for (String[] layer : this.layers) {
                for (String row : layer) {
                    for (int i = 0; i < row.length(); i++) {
                        char c = row.charAt(i);
                        if (c != ' ' && !this.symbols.containsKey(c)) {
                            throw new IllegalStateException("多方块结构 " + this.id
                                + " 中符号 '" + c + "' 未注册匹配规则");
                        }
                    }
                }
            }
            return new MultiblockStructure(this);
        }
    }
}
