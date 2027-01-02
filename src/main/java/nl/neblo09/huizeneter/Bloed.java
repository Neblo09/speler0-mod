package nl.neblo09.huizeneter;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Bloed op de muur, drie bij drie blokken groot. FACING wijst van de muur af. */
public class Bloed extends Block {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final IntegerProperty TEKST = IntegerProperty.create("tekst", 0, 8);
    static final int HUIZEN = 0, STIL = 1, DEUREN = 2, HOORT = 3, HONGER = 4, BOVEN = 5, LEAVE = 6, TERUG = 7, HAND = 8;

    public Bloed(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(TEKST, 0));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, TEKST); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return Shapes.empty(); }

    static void zet(ServerLevel l, BlockPos p, Direction kijkt, int tekst) {
        l.setBlock(p, HuizeneterMod.BLOED.get().defaultBlockState().setValue(FACING, kijkt).setValue(TEKST, tekst), Blokken.STIL);
    }
}
