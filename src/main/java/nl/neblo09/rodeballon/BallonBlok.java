package nl.neblo09.rodeballon;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.util.ForgeSoundType;

/** Rode ballon. los=false: aan een touwtje op de grond. los=true: zweeft in een kamer. */
public class BallonBlok extends Block {
    public static final BooleanProperty LOS = BooleanProperty.create("los");
    static final SoundType GELUID = new ForgeSoundType(1F, 1F, () -> BallonMod.KNAL.get(), () -> SoundEvents.WOOL_STEP,
            () -> SoundEvents.WOOL_PLACE, () -> SoundEvents.SLIME_BLOCK_HIT, () -> SoundEvents.SLIME_BLOCK_FALL);
    private static final VoxelShape TOUW = Block.box(3, 0, 3, 13, 16, 13), BOL = Block.box(2, 0, 2, 14, 16, 14);

    public BallonBlok(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LOS, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LOS);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(LOS) ? BOL : TOUW;
    }

    static BlockState staand() {
        return BallonMod.BALLON_BLOK.get().defaultBlockState();
    }

    static BlockState los() {
        return staand().setValue(LOS, true);
    }
}
