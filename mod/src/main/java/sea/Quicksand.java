package sea;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.InsideBlockEffectType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Quicksand works like powder snow: anything that walks onto it sinks in and moves slowly.
 * It does not freeze. Instead it smothers whatever sinks below eye level. Holding jump
 * struggles slowly upward. Falling blocks land on it, and a long fall ends in it without damage.
 */
public final class Quicksand extends Block {
    public static final Identifier ID = Identifier.parse("sundered_sea:quicksand");
    /** Movement multiplier inside, per tick (powder snow uses 0.9, 1.5, 0.9). */
    private static final Vec3 DRAG = new Vec3(.45, .4, .45);
    /** Upward speed while struggling; gravity takes 0.08 a tick back. */
    private static final double STRUGGLE = .19;
    private static final VoxelShape FALLING = Shapes.box(0, 0, 0, 1, .9, 1);
    private static Block block;

    private Quicksand(BlockBehaviour.Properties properties) { super(properties); }

    /** Registers the block and its item; called once from {@link SunderedSea}. */
    static void register() {
        var key = ResourceKey.create(Registries.BLOCK, ID);
        // Sand's sound, colour, hardness and tool, with a shape that depends on who touches it.
        block = Registry.register(BuiltInRegistries.BLOCK, key, new Quicksand(BlockBehaviour.Properties.ofLegacyCopy(Blocks.SAND)
            .setId(key).dynamicShape().isRedstoneConductor((s, l, p) -> false)
            .isSuffocating((s, l, p) -> true).isViewBlocking((s, l, p, box) -> true)));
        var itemKey = ResourceKey.create(Registries.ITEM, ID);
        var item = new BlockItem(block, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix());
        item.registerBlocks(Item.BY_BLOCK, item);
        Registry.register(BuiltInRegistries.ITEM, itemKey, item);
    }

    /**
     * Worlds generated for a Paper server, which cannot load this block, set the system property
     * {@code sundered_sea.quicksand} to a vanilla block id (minecraft:suspicious_sand) that marks
     * the pits instead; the Paper side turns the marker into its own quicksand.
     */
    private static final String MARKER = System.getProperty("sundered_sea.quicksand");
    private static BlockState marker;

    /** The quicksand block. Offline tools that never load the mod get plain sand instead. */
    public static BlockState state() {
        if (MARKER != null) {
            if (marker == null) marker = BuiltInRegistries.BLOCK.getValue(Identifier.parse(MARKER)).defaultBlockState();
            return marker;
        }
        return block == null ? Blocks.SAND.defaultBlockState() : block.defaultBlockState();
    }
    public static boolean is(BlockState state) { return block != null && state != null && state.is(block); }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity,
                                InsideBlockEffectApplier effects, boolean past) {
        boolean living = entity instanceof LivingEntity;
        if (!living || entity.getInBlockState().is(this)) {
            entity.makeStuckInBlock(state, DRAG);
            if (entity instanceof LivingEntity l && l.isJumping()) {
                Vec3 v = entity.getDeltaMovement();
                entity.setDeltaMovement(v.x, Math.max(v.y, STRUGGLE), v.z);
            }
        }
        if (level instanceof ServerLevel server) {
            Vec3 moved = entity.getKnownMovement();
            if ((moved.x != 0 || moved.z != 0) && server.getRandom().nextInt(3) == 0)
                server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
                    entity.getX(), pos.getY() + 1, entity.getZ(), 2, .2, .05, .2, 0);
            // Sunk past the eyes: it smothers, half a heart every half second.
            if (entity instanceof LivingEntity l && !l.isSpectator()
                    && level.getBlockState(BlockPos.containing(l.getEyePosition())).is(this))
                l.hurtServer(server, l.damageSources().inWall(), 1);
        }
        effects.apply(InsideBlockEffectType.EXTINGUISH);
    }

    @Override
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, double fallDistance) {
        // The sand takes the fall.
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (!context.isPlacement() && context instanceof EntityCollisionContext c && c.getEntity() != null) {
            Entity entity = c.getEntity();
            if (entity instanceof FallingBlockEntity) return Shapes.block();
            // Like powder snow, a long fall lands on top first and then sinks.
            if (entity.fallDistance > 2.5) return FALLING;
        }
        return Shapes.empty();
    }

    @Override
    protected VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.block();
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) { return false; }
}
