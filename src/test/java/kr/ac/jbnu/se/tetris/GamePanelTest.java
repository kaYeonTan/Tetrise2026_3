package kr.ac.jbnu.se.tetris;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Random;
import kr.ac.jbnu.se.tetris.boss.Blueprint;
import kr.ac.jbnu.se.tetris.repository.Repositories;
import kr.ac.jbnu.se.tetris.core.GameSession;
import kr.ac.jbnu.se.tetris.piece.RotationState;
import kr.ac.jbnu.se.tetris.core.PlayerAction;
import kr.ac.jbnu.se.tetris.core.GameEngine;
import kr.ac.jbnu.se.tetris.core.LineClearClock;
import kr.ac.jbnu.se.tetris.input.KeyAction;
import kr.ac.jbnu.se.tetris.integration.CoopEngineBridge;
import kr.ac.jbnu.se.tetris.persistence.CoopGameMemento;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GamePanelTest {

    GamePanel p;
    Repositories repos;

    @BeforeEach
    void setUp() {
        repos = Repositories.at(Path.of("target/testdata"));
        p = new GamePanel(repos);
        p.timer.stop();
        p.newGame(false);
    }

    @Test
    void bagTest() {
        GameSession session = p.aEngineBridge.session();
        HashSet<Tetrominoes> set = new HashSet<>();
        set.add(session.curPiece.getShape());
        for (int i = 0; i < 6; i++) {
            set.add(session.randomizer.peekAt(i));
        }
        assertEquals(7, set.size());
    }

    @Test
    void baseGravityDelayUsesStageAndPlayTimeWithAMinimum() {
        int[] expectedDelays = {2_000, 1_850, 1_700, 1_550, 1_400};

        for (int stage = 1; stage <= expectedDelays.length; stage++) {
            p.stage = stage;
            assertEquals(expectedDelays[stage - 1], p.baseDropIntervalMillis());
        }

        p.gameTime = 60_000;
        assertEquals(1_200, p.baseDropIntervalMillis());
        p.gameTime = Long.MAX_VALUE;
        assertEquals(400, p.baseDropIntervalMillis());
    }

    @Test
    void singlePlayerUpdatesTheTimerAndAppliesBossAcceleration() throws ReflectiveOperationException {
        Board board = singlePlayerBoard(p);
        board.timer.stop();
        assertEquals(2_000, board.timer.getDelay());

        p.update(29_999);
        assertEquals(2_000, board.timer.getDelay());
        p.update(1);
        assertEquals(1_900, board.timer.getDelay());

        p.stage = 4;
        p.startStage();
        board.timer.stop();
        assertEquals(1_450, board.timer.getDelay());
        p.gameTime = 59_999;
        p.restoreBossPatternTimer(29_999);
        p.update(1);
        assertEquals(1_350 / 5, board.timer.getDelay());
        p.update(5_000);
        assertEquals(1_350, board.timer.getDelay());
    }

    @Test
    void localCoopGravityUsesElapsedTimeForBothPlayers() {
        p.newGame(true);
        GameSession first = p.coopEngineBridge.session(0);
        GameSession second = p.coopEngineBridge.session(1);
        int initialP1Y = first.curY;
        int initialP2Y = second.curY;

        for (int frame = 0; frame < 62; frame++) {
            p.update(32);
        }
        assertEquals(initialP1Y, first.curY);
        assertEquals(initialP2Y, second.curY);

        p.update(24);
        assertEquals(initialP1Y - 1, first.curY);
        assertEquals(initialP2Y - 1, second.curY);

        p.update(1_992);
        assertEquals(initialP1Y - 2, first.curY);
        assertEquals(initialP2Y - 2, second.curY);

        p.gameTime = 30_000;
        p.update(1_899);
        assertEquals(initialP1Y - 2, first.curY);
        assertEquals(initialP2Y - 2, second.curY);
        p.update(1);
        assertEquals(initialP1Y - 3, first.curY);
        assertEquals(initialP2Y - 3, second.curY);
    }

    @Test
    void tetrisDamage() throws Exception {
        Board board = singlePlayerBoard(p);
        board.timer.stop();
        GameEngine engine = board.getEngine();
        GameSession session = p.aEngineBridge.session();
        engine.replaceCurrentPiece(Tetrominoes.LINE_SHAPE);
        for (int y = 0; y < 4; y++) {
            for (int x = 0; x < GameSession.WIDTH; x++) {
                if (x != session.curX) {
                    session.cells[y * GameSession.WIDTH + x] = Tetrominoes.SQUARE_SHAPE;
                }
            }
        }
        engine.hardDrop();
        LineClearClock.expire(engine);
        engine.tick();
        p.update(1);

        assertEquals(4, p.p1Lines);
        assertEquals(40, p.bossHp);
    }

    @Test
    void wallKick() {
        p.newGame(true);
        GameSession session = p.coopEngineBridge.session(0);
        p.coopEngineBridge.getEngine().engine(0).replaceCurrentPiece(Tetrominoes.T_SHAPE);
        p.performCoopAction(0, PlayerAction.SOFT_DROP, false);
        p.performCoopAction(0, PlayerAction.SOFT_DROP, false);
        p.performCoopAction(0, PlayerAction.ROTATE_CCW, false);
        for (int i = 0; i < GameSession.WIDTH; i++) {
            p.performCoopAction(0, PlayerAction.MOVE_LEFT, false);
        }
        assertEquals(0, session.curX);
        assertFalse(session.canPlace(session.curPiece.rotateRight(), session.curX, session.curY),
                "전제: 제자리에서는 벽에 막혀야 한다");

        p.performCoopAction(0, PlayerAction.ROTATE_CW, false);

        assertEquals(RotationState.SPAWN, session.curPiece.getRotationState());
        assertEquals(1, session.curX);
    }

    @Test
    void holdOnce() {
        p.newGame(true);
        GameSession session = p.coopEngineBridge.session(0);
        Tetrominoes first = session.curPiece.getShape();
        p.performCoopAction(0, PlayerAction.HOLD, false);
        p.performCoopAction(0, PlayerAction.HOLD, false);
        assertEquals(first, session.hold.getStored());
    }

    @Test
    void twoPlayerDoublesBossMax() {
        p.newGame(false);
        p.stage = 1;
        p.startStage();
        assertEquals(100, p.bossMax);
        p.newGame(true);
        p.stage = 1;
        p.startStage();
        assertEquals(200, p.bossMax);
    }

    @Test
    void saveLoad() {
        p.newGame(true);
        p.setLoginUser("tester");
        p.coopEngineBridge.restoreScore(0, 500, 3);
        p.coopEngineBridge.restoreScore(1, 700, 4);
        p.coopEngineBridge.session(1).cells[3] = Tetrominoes.T_SHAPE;
        p.performCoopAction(1, PlayerAction.HOLD, false);
        Tetrominoes held = p.coopEngineBridge.session(1).hold.getStored();
        assertTrue(repos.saves().saveGame(p));
        GamePanel q = new GamePanel(repos);
        q.timer.stop();
        assertTrue(repos.saves().loadGame(p.saveFile, q));
        assertEquals(500, q.p1Score);
        assertEquals(700, q.p2Score);
        assertEquals(4, q.p2Lines);
        assertEquals(Tetrominoes.T_SHAPE, q.coopEngineBridge.session(1).shapeAt(3, 0));
        assertEquals(held, q.coopEngineBridge.session(1).hold.getStored());
        assertTrue(q.isTwoPlayer);
        repos.saves().deleteSave(p.saveFile);
    }

    @Test
    void stageThreeSaveKeepsSelectedBlueprintAndPlayTime() throws ReflectiveOperationException {
        p.setLoginUser("tester");
        p.stage = 3;
        p.startStage();
        p.gameTime = 60_000;
        int selectedBlueprint = p.bossPattern.blueprintIndex();

        assertTrue(repos.saves().saveGame(p));
        GamePanel loaded = new GamePanel(repos);
        loaded.timer.stop();
        assertTrue(repos.saves().loadGame(p.saveFile, loaded));
        assertEquals(selectedBlueprint, loaded.bossPattern.blueprintIndex());
        Board loadedBoard = singlePlayerBoard(loaded);
        loadedBoard.timer.stop();
        assertEquals(1_500, loadedBoard.timer.getInitialDelay());
        repos.saves().deleteSave(p.saveFile);
    }

    private static Board singlePlayerBoard(GamePanel panel) throws ReflectiveOperationException {
        var boardField = panel.aEngineBridge.getClass().getDeclaredField("board");
        boardField.setAccessible(true);
        return (Board) boardField.get(panel.aEngineBridge);
    }

    @Test
    void risingPatternMovesBothTwoPlayerBoardsImmediately() {
        p.newGame(true);
        GameSession first = p.coopEngineBridge.session(0);
        GameSession second = p.coopEngineBridge.session(1);
        int p1Y = first.curY;
        int p2Y = second.curY;
        p.raiseBlocks();
        assertEquals(9, occupiedCells(first, 0));
        assertEquals(9, occupiedCells(second, 0));
        assertEquals(p1Y + 1, first.curY);
        assertEquals(p2Y + 1, second.curY);
    }

    @Test
    void risingPatternEndsLocalCoopWhenEitherTopRowIsOccupied() {
        for (int player = 0; player < 2; player++) {
            p.newGame(true);
            GameSession full = p.coopEngineBridge.session(player);
            full.cells[(GameSession.HEIGHT - 1) * GameSession.WIDTH + 4] = Tetrominoes.T_SHAPE;

            p.raiseBlocks(2);

            assertEquals(GamePanel.SCREEN_RESULT, p.getScreen());
            assertEquals(0, occupiedCells(full, 0));
        }
    }

    @Test
    void onlineHostTicksRisingPatternAndRaisesBothAuthoritativeBoards() {
        p.newGame(true);
        p.isOnlineCoop = true;
        p.localPlayerIndex = 0;
        p.stage = 2;
        p.startStage();
        p.coopEngineBridge = new CoopEngineBridge(p);
        p.coopEngineBridge.startOnlineHost(2, 7L);
        p.coopEngineBridge.getEngine().engine(0).softDropOnce();
        p.coopEngineBridge.getEngine().engine(1).softDropOnce();
        p.coopEngineBridge.getEngine().engine(0).pause();
        p.coopEngineBridge.getEngine().engine(1).pause();

        p.update(31);
        assertEquals(31, p.bossTimer);

        GameSession player0 = p.coopEngineBridge.session(0);
        GameSession player1 = p.coopEngineBridge.session(1);
        int player0Y = player0.curY;
        int player1Y = player1.curY;
        p.raiseBlocks();

        assertEquals(9, occupiedCells(player0, 0));
        assertEquals(9, occupiedCells(player1, 0));
        assertEquals(player0Y + 1, player0.curY);
        assertEquals(player1Y + 1, player1.curY);
    }

    @Test
    void onlinePlayersUseRealTicksAndTheSharedPlayTimeForGravity() {
        p.beginOnlineCoop(0, "gravity-test", 7L);
        GamePanel guest = new GamePanel(repos);
        guest.timer.stop();
        guest.beginOnlineCoop(1, "gravity-test", 7L);
        GameSession hostBoard = p.coopEngineBridge.session(0);
        GameSession guestBoard = guest.coopEngineBridge.session(1);
        int hostY = hostBoard.curY;
        int guestY = guestBoard.curY;

        p.update(1_999);
        guest.update(1_999);
        assertEquals(hostY, hostBoard.curY);
        assertEquals(guestY, guestBoard.curY);
        p.update(1);
        guest.update(1);
        assertEquals(hostY - 1, hostBoard.curY);
        assertEquals(guestY - 1, guestBoard.curY);

        p.gameTime = 29_999;
        p.update(1);
        CoopGameMemento snapshot = p.coopEngineBridge.createMemento("gravity-test");
        guest.coopEngineBridge.syncGuestFromMemento(snapshot);
        assertEquals(30_000, guest.gameTime);
        int syncedGuestY = guestBoard.curY;
        guest.update(1_899);
        assertEquals(syncedGuestY, guestBoard.curY);
        guest.update(1);
        p.update(1_899);
        assertEquals(syncedGuestY - 1, guestBoard.curY);
        assertEquals(hostY - 2, hostBoard.curY);
    }

    @Test
    void randomKeyPatternUsesElapsedTimeForActivationAndExpiry() {
        p.newGame(true);
        p.stage = 5;
        p.startStage();
        p.restoreBossPatternTimer(19_970);

        p.update(31);
        assertNotNull(p.temporaryPrimaryKeyMapping);
        assertEquals(10_031, p.randomKeyEnd);

        p.update(9_999);
        assertNotNull(p.temporaryPrimaryKeyMapping);
        p.update(1);
        assertNull(p.temporaryPrimaryKeyMapping);
    }

    @Test
    void onlineRandomKeyMappingUsesEachClientsSinglePlayerKeys() {
        kr.ac.jbnu.se.tetris.input.KeyBindings savedSingleKeys = GamePanel.keySingle().copy();
        try {
            int[] hostSingleKeys = {101, 102, 103, 104, 105, 106, 107};
            int[] hostMapping = {1, 2, 3, 4, 5, 6, 0};
            int[] guestMapping = {6, 5, 4, 3, 2, 1, 0};
            setSingleKeys(hostSingleKeys);
            p.newGame(true);
            p.isOnlineCoop = true;
            p.localPlayerIndex = 0;
            p.stage = 5;
            p.startStage();
            p.applyTemporaryKeyMappings(hostMapping, guestMapping, 10_000);

            assertArrayEquals(new int[]{102, 103, 104, 105, 106, 107, 101}, p.currentPrimaryKeys());

            CoopGameMemento sync = new CoopGameMemento();
            sync.stage = 5;
            sync.blueprintIndex = -1;
            sync.gameTime = p.gameTime;
            sync.bossTimer = p.bossTimer;
            p.fillOnlineBossSyncFields(sync);
            assertArrayEquals(hostMapping, sync.randomKeyMappingForPlayer0);
            assertArrayEquals(guestMapping, sync.randomKeyMappingForPlayer1);

            int[] guestSingleKeys = {201, 202, 203, 204, 205, 206, 207};
            setSingleKeys(guestSingleKeys);
            p.localPlayerIndex = 1;
            p.applyOnlineBossSync(sync);

            assertArrayEquals(new int[]{207, 206, 205, 204, 203, 202, 201}, p.currentPrimaryKeys());
        } finally {
            for (KeyAction action : KeyAction.values()) {
                GamePanel.keySingle().set(action, savedSingleKeys.get(action));
            }
        }
    }

    private static void setSingleKeys(int[] codes) {
        for (KeyAction action : KeyAction.values()) {
            GamePanel.keySingle().set(action, codes[action.ordinal()]);
        }
    }

    @Test
    void stageFiveRandomKeyGuideRendersAboveBoss() {
        p.stage = 5;
        p.startStage();
        p.applyTemporaryKeyMappings(new int[]{1, 2, 3, 4, 5, 6, 0}, null, 10_000);
        BufferedImage image = new BufferedImage(1280, 720, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        try {
            p.drawRandomKeyGuide(graphics, 1100, 592);
        } finally {
            graphics.dispose();
        }

        assertTrue((image.getRGB(970, 398) >>> 24) > 0);
    }

    private static int occupiedCells(GameSession session, int y) {
        int occupied = 0;
        for (int x = 0; x < GameSession.WIDTH; x++) {
            if (session.shapeAt(x, y) != Tetrominoes.NO_SHAPE) {
                occupied++;
            }
        }
        return occupied;
    }

    @Test
    void twoPlayerStageThreeBagCanContainPentomino() {
        p.random = new Random(7);
        p.newGame(true);
        p.stage = 3;
        p.startStage();
        GameSession session = p.coopEngineBridge.session(0);
        boolean found = false;
        for (int i = 0; i < 700 && !found; i++) {
            found = Shape.isPentomino(session.randomizer.peekAt(i));
        }
        assertTrue(found);
    }

    @Test
    void twoPlayerPentominoLocksFiveCells() {
        p.newGame(true);
        p.coopEngineBridge.getEngine().engine(0).replaceCurrentPiece(Tetrominoes.P5_P);
        p.performCoopAction(0, PlayerAction.HARD_DROP, false);
        long cells = Arrays.stream(p.coopEngineBridge.session(0).cells)
                .filter(cell -> cell == Tetrominoes.P5_P)
                .count();
        assertEquals(5, cells);
    }

    @Test
    void twoPlayerStageThreeCombinesBoardsAndRejectsEmptyCellViolations() {
        p.newGame(true);
        p.stage = 3;
        p.startStage();
        Blueprint blueprint = p.bossPattern.blueprint();

        for (int row = 0; row < Blueprint.ROWS; row++) {
            for (int column = 0; column < Blueprint.COLUMNS; column++) {
                if (blueprint.isTarget(row, column)) {
                    fill(p, (row + column) % 2, row, column, Tetrominoes.T_SHAPE);
                }
            }
        }
        int forbiddenRow = -1;
        int forbiddenColumn = -1;
        for (int row = 0; row < Blueprint.ROWS && forbiddenRow < 0; row++) {
            for (int column = 0; column < Blueprint.COLUMNS; column++) {
                if (blueprint.mustBeEmpty(row, column)) {
                    forbiddenRow = row;
                    forbiddenColumn = column;
                    break;
                }
            }
        }
        fill(p, 0, forbiddenRow, forbiddenColumn, Tetrominoes.T_SHAPE);
        p.notifyBossBoardChanged();
        assertFalse(p.stageClear);

        fill(p, 0, forbiddenRow, forbiddenColumn, Tetrominoes.NO_SHAPE);
        p.notifyBossBoardChanged();
        assertTrue(p.stageClear);
    }

    @Test
    void stageThreeMarksTargetFilledOnlyByOtherPlayer() {
        p.newGame(true);
        p.stage = 3;
        p.startStage();
        Blueprint blueprint = p.bossPattern.blueprint();
        int targetRow = -1;
        int targetColumn = -1;
        for (int row = 0; row < Blueprint.ROWS && targetRow < 0; row++) {
            for (int column = 0; column < Blueprint.COLUMNS; column++) {
                if (blueprint.isTarget(row, column)) {
                    targetRow = row;
                    targetColumn = column;
                    break;
                }
            }
        }

        fill(p, 1, targetRow, targetColumn, Tetrominoes.T_SHAPE);
        assertTrue(p.isBlueprintCellFilledByOtherPlayer(0, targetRow, targetColumn));
        assertFalse(p.isBlueprintCellFilledByOtherPlayer(1, targetRow, targetColumn));

        fill(p, 0, targetRow, targetColumn, Tetrominoes.T_SHAPE);
        assertFalse(p.isBlueprintCellFilledByOtherPlayer(0, targetRow, targetColumn));
    }

    private static void fill(GamePanel panel, int player, int row, int column, Tetrominoes shape) {
        int engineY = Blueprint.ROWS - 1 - row;
        panel.coopEngineBridge.session(player).cells[engineY * GameSession.WIDTH + column] = shape;
    }
}
