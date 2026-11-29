package kr.ac.jbnu.se.tetris.boss.brain;

import java.util.List;

import kr.ac.jbnu.se.tetris.Tetrominoes;


public final class OptionGenerator {

    private static final List<Tetrominoes> FORCED_PIECES = List.of(
            Tetrominoes.LINE_SHAPE, Tetrominoes.SQUARE_SHAPE, Tetrominoes.T_SHAPE,
            Tetrominoes.S_SHAPE, Tetrominoes.Z_SHAPE, Tetrominoes.L_SHAPE, Tetrominoes.MIRRORED_L_SHAPE);

    public List<Integer> garbageHoles() {
        return java.util.stream.IntStream.range(0, Grid.WIDTH).boxed().toList();
    }

    public List<Tetrominoes> forcedPieces() {
        return FORCED_PIECES;
    }
}
