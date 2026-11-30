package kr.ac.jbnu.se.tetris;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import kr.ac.jbnu.se.tetris.core.GameEngine;
import kr.ac.jbnu.se.tetris.core.LineClearClock;
import kr.ac.jbnu.se.tetris.core.GameSession;
import kr.ac.jbnu.se.tetris.repository.Repositories;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 1인 플레이를 저장한 뒤 새 화면에서 불러왔을 때 게임 상태가 이어지는지 확인한다.
 * 1인 플레이의 실제 상태는 GameEngine의 GameSession에 있으므로 그 값을 비교한다.
 */
class SinglePlayerSaveLoadTest {

    private static final long SEED = 1234L;

    @TempDir
    Path dataDir;

    private final List<GamePanel> panels = new ArrayList<>();
    private Repositories repos;
    private GamePanel original;

    @BeforeEach
    void playSomeTurns() throws ReflectiveOperationException {
        repos = Repositories.at(dataDir);
        original = newPanel();
        original.setLoginUser("tester");
        original.newGame(false);

        GameEngine engine = stopTimerAndGetEngine(original);
        engine.startWithSeed(SEED);
        engine.hold();
        engine.hardDrop();
        engine.hardDrop();
        engine.hardDrop();
        original.update(16); // 한 프레임: 엔진 점수를 화면 값에 반영한다
    }

    @AfterEach
    void stopTimers() throws ReflectiveOperationException {
        for (GamePanel panel : panels) {
            panel.timer.stop();
            if (panel.aEngineBridge != null) {
                stopTimerAndGetEngine(panel);
            }
        }
    }

    /** 대조군: 화면(GamePanel)이 직접 가진 값은 지금도 복원된다. */
    @Test
    void stageAndBossHealthSurviveSaveAndLoad() throws ReflectiveOperationException {
        original.bossHp = 55;

        GamePanel loaded = saveAndLoad();

        assertEquals(original.stage, loaded.stage);
        assertEquals(55, loaded.bossHp);
    }

    @Test
    void boardSurvivesSaveAndLoad() throws ReflectiveOperationException {
        Tetrominoes[] saved = session(original).cells.clone();
        assertTrue(Arrays.stream(saved).anyMatch(cell -> cell != Tetrominoes.NO_SHAPE),
                "전제: 저장 전 보드에 쌓인 블록이 있어야 한다");

        GamePanel loaded = saveAndLoad();

        assertArrayEquals(saved, session(loaded).cells, "불러온 보드가 저장한 보드와 다르다");
    }

    @Test
    void heldPieceSurvivesSaveAndLoad() throws ReflectiveOperationException {
        Tetrominoes saved = session(original).hold.getStored();
        assertNotSame(Tetrominoes.NO_SHAPE, saved, "전제: 저장 전 홀드 칸에 블록이 있어야 한다");

        GamePanel loaded = saveAndLoad();

        assertEquals(saved, session(loaded).hold.getStored(), "홀드한 블록이 복원되지 않았다");
    }

    @Test
    void currentAndNextPiecesSurviveSaveAndLoad() throws ReflectiveOperationException {
        List<Tetrominoes> saved = upcomingPieces(session(original));

        GamePanel loaded = saveAndLoad();

        assertEquals(saved, upcomingPieces(session(loaded)), "현재 블록과 다음 블록 순서가 달라졌다");
    }

    @Test
    void scoreSurvivesTheFirstFrameAfterLoad() throws ReflectiveOperationException {
        int saved = original.p1Score;
        assertTrue(saved > 0, "전제: 저장 전 점수가 있어야 한다");

        GamePanel loaded = saveAndLoad();
        assertEquals(saved, loaded.p1Score, "불러온 직후 점수");

        loaded.update(16);

        assertEquals(saved, loaded.p1Score, "불러온 뒤 한 프레임이 지나면 점수가 바뀐다");
    }

    @Test
    void activePiecePositionRotationAndHoldLockSurviveSaveAndLoad() throws ReflectiveOperationException {
        GameEngine engine = stopTimerAndGetEngine(original);
        engine.hold();
        boolean rotated = engine.rotateRight();
        boolean moved = engine.moveLeft();
        assertTrue(rotated || moved, "전제: 블록이 움직여야 한다");
        GameSession saved = session(original);

        GameSession loaded = session(saveAndLoad());

        assertEquals(saved.curX, loaded.curX);
        assertEquals(saved.curY, loaded.curY);
        assertEquals(saved.curPiece.getRotationState(), loaded.curPiece.getRotationState());
        assertArrayEquals(saved.curPiece.copyCoords(), loaded.curPiece.copyCoords());
        assertTrue(loaded.holdLocked, "이번 블록에서 이미 홀드했다는 상태가 유지되어야 한다");
    }

    @Test
    void lineClearInProgressFinishesAfterLoad() throws Exception {
        GameEngine engine = stopTimerAndGetEngine(original);
        GameSession before = session(original);
        before.clearBoard();
        engine.replaceCurrentPiece(Tetrominoes.LINE_SHAPE);
        for (int x = 0; x < GameSession.WIDTH; x++) {
            if (x != before.curX) {
                before.cells[x] = Tetrominoes.SQUARE_SHAPE;
            }
        }
        engine.hardDrop();
        assertTrue(engine.isLineClearAnim(), "전제: 줄 삭제 연출 중에 저장한다");
        original.update(16);
        int bossHpBeforeClear = original.bossHp;

        GamePanel loaded = saveAndLoad();
        GameEngine loadedEngine = stopTimerAndGetEngine(loaded);
        LineClearClock.expire(loadedEngine);
        loadedEngine.tick();

        GameSession after = session(loaded);
        assertEquals(1, after.linesRemoved);
        assertTrue(after.score > before.score, "줄 삭제 점수가 더해져야 한다");
        assertNotSame(Tetrominoes.NO_SHAPE, after.curPiece.getShape(), "다음 블록이 나와야 한다");
        assertEquals(3, Arrays.stream(after.cells, 0, GameSession.WIDTH * 4)
                .filter(cell -> cell == Tetrominoes.LINE_SHAPE).count());
        assertEquals(bossHpBeforeClear - 10, loaded.bossHp);
    }

    /** 엔진 상태가 기록되지 않던 때의 1인 저장(빈 숫자 보드): 보드는 알 수 없지만 점수는 이어져야 한다. */
    @Test
    void oldSaveWithoutEngineStateStillKeepsScore() throws Exception {
        Path file = dataDir.resolve("old.txt");
        Files.write(file, List.of("user=tester", "date=1", "players=1", "stage=1", "bossHp=80",
                "bossTimer=0", "blueprint=-1", "gameTime=5000",
                "p1=2,0,3,3,-1,0,94,0,0", "p1Next=1,3,4", "p1Bag=5,6", "p1Board=" + "0".repeat(240)));

        GamePanel loaded = newPanel();
        assertTrue(repos.saves().loadGame(file.toString(), loaded), "불러오기 실패");
        stopTimerAndGetEngine(loaded);
        loaded.update(16);

        assertEquals(94, loaded.p1Score);
        assertEquals(80, loaded.bossHp);
    }

    private GamePanel saveAndLoad() throws ReflectiveOperationException {
        assertTrue(repos.saves().saveGame(original), "저장 실패");
        GamePanel loaded = newPanel();
        assertTrue(repos.saves().loadGame(original.saveFile, loaded), "불러오기 실패");
        stopTimerAndGetEngine(loaded);
        return loaded;
    }

    private GamePanel newPanel() {
        GamePanel panel = new GamePanel(repos);
        panel.timer.stop();
        panels.add(panel);
        return panel;
    }

    private static List<Tetrominoes> upcomingPieces(GameSession session) {
        return List.of(session.curPiece.getShape(), session.randomizer.peekAt(0),
                session.randomizer.peekAt(1), session.randomizer.peekAt(2));
    }

    private static GameSession session(GamePanel panel) {
        return panel.aEngineBridge.session();
    }

    /** 테스트 도중 중력 타이머가 블록을 움직이지 않도록 멈춘다. */
    private static GameEngine stopTimerAndGetEngine(GamePanel panel) throws ReflectiveOperationException {
        var boardField = panel.aEngineBridge.getClass().getDeclaredField("board");
        boardField.setAccessible(true);
        Board board = (Board) boardField.get(panel.aEngineBridge);
        board.timer.stop();
        return board.getEngine();
    }
}
