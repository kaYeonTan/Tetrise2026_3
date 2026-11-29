package kr.ac.jbnu.se.tetris;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import kr.ac.jbnu.se.tetris.core.GameSession;
import kr.ac.jbnu.se.tetris.integration.CoopEngineBridge;
import kr.ac.jbnu.se.tetris.network.coop.CoopSnapshot;
import kr.ac.jbnu.se.tetris.persistence.CoopGameMemento;
import kr.ac.jbnu.se.tetris.persistence.LegacySaveConverter;
import kr.ac.jbnu.se.tetris.repository.Repositories;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 엔진 도입 전 형식(숫자 보드)의 저장을 계속 불러올 수 있는지 확인한다. */
class LegacySaveCompatibilityTest {

    @TempDir
    Path dataDir;

    /** 24×10 보드. 바닥 줄: T(3) 한 칸, 쓰레기(8) 한 칸, 펜토미노(9) 한 칸. */
    private static String legacyBoard() {
        return "0".repeat(230) + "3890000000";
    }

    @Test
    void legacyTwoPlayerTextSaveRestoresBoardsHoldNextAndScore() throws Exception {
        Path file = dataDir.resolve("legacy.txt");
        Files.write(file, List.of("user=tester", "date=1", "players=2", "stage=2", "bossHp=150",
                "bossTimer=0", "blueprint=-1", "gameTime=1000",
                "p1=2,0,3,3,0,1,500,3,0", "p1Next=1,3,4", "p1Bag=5,6", "p1Board=" + legacyBoard(),
                "p2=0,1,3,3,-1,0,700,4,0", "p2Next=6,5,4", "p2Bag=", "p2Board=" + "0".repeat(240)),
                StandardCharsets.UTF_8);
        GamePanel panel = new GamePanel(Repositories.at(dataDir));
        panel.timer.stop();

        assertTrue(Repositories.at(dataDir).saves().loadGame(file.toString(), panel));

        GameSession first = panel.coopEngineBridge.session(0);
        assertEquals(Tetrominoes.T_SHAPE, first.shapeAt(0, 0));
        assertEquals(Tetrominoes.SQUARE_SHAPE, first.shapeAt(1, 0));
        assertEquals(Tetrominoes.P5_P, first.shapeAt(2, 0));
        assertEquals(Tetrominoes.T_SHAPE, first.curPiece.getShape());
        assertEquals(Tetrominoes.LINE_SHAPE, first.hold.getStored());
        assertTrue(first.holdLocked);
        assertEquals(Tetrominoes.SQUARE_SHAPE, first.randomizer.peekAt(0));
        assertEquals(Tetrominoes.S_SHAPE, first.randomizer.peekAt(1));
        assertEquals(500, panel.p1Score);
        assertEquals(700, panel.p2Score);
        assertEquals(4, panel.p2Lines);
        assertEquals(150, panel.bossHp);
    }

    @Test
    void brokenLegacyBoardFailsToLoad() throws Exception {
        Path file = dataDir.resolve("broken.txt");
        Files.write(file, List.of("user=tester", "date=1", "players=1", "stage=1", "bossHp=100",
                "bossTimer=0", "blueprint=-1", "gameTime=0",
                "p1=0,0,3,3,-1,0,0,0,0", "p1Next=1", "p1Bag=", "p1Board=000"), StandardCharsets.UTF_8);
        GamePanel panel = new GamePanel(Repositories.at(dataDir));
        panel.timer.stop();

        assertFalse(Repositories.at(dataDir).saves().loadGame(file.toString(), panel));
    }

    @Test
    void legacyCoopSnapshotBecomesAPlayableEngineGame() {
        CoopSnapshot snapshot = new CoopSnapshot();
        snapshot.stage = 2;
        snapshot.bossHp = 210;
        snapshot.bossMax = 300;
        snapshot.p1.type = 6;
        snapshot.p1.next = List.of(5, 4);
        snapshot.p1.board = legacyBoard();
        snapshot.p1.score = 40;
        snapshot.p2.type = 1;
        snapshot.p2.board = "0".repeat(240);
        CoopGameMemento memento = new CoopGameMemento();
        memento.stage = 2;
        memento.seed = 7L;
        memento.panelSnapshotJson = new Gson().toJson(snapshot);

        LegacySaveConverter.upgrade(memento);
        GamePanel panel = new GamePanel(Repositories.at(dataDir));
        panel.timer.stop();
        CoopEngineBridge.applyLoadedMemento(panel, memento);

        GameSession first = panel.coopEngineBridge.session(0);
        assertEquals(Tetrominoes.T_SHAPE, first.shapeAt(0, 0));
        assertEquals(Tetrominoes.L_SHAPE, first.curPiece.getShape());
        assertEquals(Tetrominoes.MIRRORED_L_SHAPE, first.randomizer.peekAt(0));
        assertEquals(Tetrominoes.SQUARE_SHAPE, panel.coopEngineBridge.session(1).curPiece.getShape());
        assertEquals(40, panel.p1Score);
        assertEquals(210, panel.bossHp);
        assertTrue(panel.coopEngineBridge.isDriving());
    }
}
