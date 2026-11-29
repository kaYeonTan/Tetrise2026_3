package kr.ac.jbnu.se.tetris.persistence;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.Gson;

import kr.ac.jbnu.se.tetris.Tetrominoes;
import kr.ac.jbnu.se.tetris.core.GameSession;
import kr.ac.jbnu.se.tetris.network.coop.CoopPlayerSnapshot;
import kr.ac.jbnu.se.tetris.network.coop.CoopSnapshot;
import kr.ac.jbnu.se.tetris.piece.RandomizerState;
import kr.ac.jbnu.se.tetris.piece.SevenBagRandomizer;

/**
 * 엔진 도입 전 형식(24×10 숫자 보드, 블록 번호)의 저장을 엔진 상태로 바꾼다.
 * 쌓인 블록·홀드·다음 블록·점수는 그대로 옮기고, 떨어지던 블록은 맨 위에서 다시 시작한다.
 */
public final class LegacySaveConverter {

	private static final int ROWS = 24;
	private static final int GARBAGE_VALUE = 8;
	private static final int PENTOMINO_VALUE = 9;

	/** 예전 블록 번호(0~11) 순서. 보드의 칸 값 1~7은 번호 0~6에 1을 더한 값이다. */
	private static final Tetrominoes[] TYPES = {
			Tetrominoes.LINE_SHAPE, Tetrominoes.SQUARE_SHAPE, Tetrominoes.T_SHAPE, Tetrominoes.S_SHAPE,
			Tetrominoes.Z_SHAPE, Tetrominoes.MIRRORED_L_SHAPE, Tetrominoes.L_SHAPE, Tetrominoes.P5_P,
			Tetrominoes.P5_U, Tetrominoes.P5_V, Tetrominoes.P5_X, Tetrominoes.P5_F };

	private LegacySaveConverter() {
	}

	/** 한 플레이어의 예전 상태를 엔진 상태로 바꾼다. 보드나 블록 번호가 깨졌으면 IllegalArgumentException. */
	public static SessionMemento toSession(CoopPlayerSnapshot src, int playerIndex, int stage, long seed) {
		GameSession session = new GameSession(playerIndex);
		session.randomizer = randomizer(src, stage, seed);
		fillCells(session, src.board);
		Tetrominoes active = shapeOfType(src.type);
		if (active == Tetrominoes.NO_SHAPE) {
			session.spawnPiece();
		} else {
			session.spawnShape(active);
		}
		session.hold.setStored(shapeOfType(src.hold));
		session.holdLocked = src.holdUsed;
		session.score = src.score;
		session.linesRemoved = src.lines;
		return MementoMapper.fromSession(session);
	}

	/** 엔진 상태 없이 panelSnapshotJson만 있는 예전 협동 저장에 두 플레이어의 엔진 상태를 채운다. */
	public static void upgrade(CoopGameMemento m) {
		if (m == null || (m.player0 != null && m.player1 != null)
				|| m.panelSnapshotJson == null || m.panelSnapshotJson.isBlank()) {
			return;
		}
		CoopSnapshot snapshot = new Gson().fromJson(m.panelSnapshotJson, CoopSnapshot.class);
		if (snapshot == null || snapshot.p1 == null || snapshot.p2 == null) {
			return;
		}
		if (snapshot.stage > 0) {
			m.stage = snapshot.stage;
			m.bossHp = snapshot.bossHp;
			m.bossMax = snapshot.bossMax;
			m.bossTimer = snapshot.bossTimer;
			m.gameTime = snapshot.gameTime;
			m.stageClear = snapshot.stageClear;
			m.blizzardEnd = snapshot.blizzardEnd;
		}
		m.player0 = toSession(snapshot.p1, 0, m.stage, m.seed);
		m.player1 = toSession(snapshot.p2, 1, m.stage, m.seed + 1L);
		m.panelSnapshotJson = null;
	}

	private static SevenBagRandomizer randomizer(CoopPlayerSnapshot src, int stage, long seed) {
		SevenBagRandomizer randomizer = new SevenBagRandomizer(seed);
		randomizer.setStage(stage);
		List<Tetrominoes> upcoming = new ArrayList<>();
		addShapes(upcoming, src.next);
		addShapes(upcoming, src.bag);
		if (!upcoming.isEmpty()) {
			randomizer.restoreState(new RandomizerState(seed, 0, upcoming.toArray(new Tetrominoes[0])));
		}
		return randomizer;
	}

	private static void addShapes(List<Tetrominoes> target, List<Integer> types) {
		if (types == null) {
			return;
		}
		for (int type : types) {
			Tetrominoes shape = shapeOfType(type);
			if (shape != Tetrominoes.NO_SHAPE) {
				target.add(shape);
			}
		}
	}

	/** 번호 -1은 빈 칸(홀드 없음)이다. */
	private static Tetrominoes shapeOfType(int type) {
		if (type == -1) {
			return Tetrominoes.NO_SHAPE;
		}
		if (type < 0 || type >= TYPES.length) {
			throw new IllegalArgumentException("Unknown legacy piece type: " + type);
		}
		return TYPES[type];
	}

	/** 예전 보드는 위에서부터 한 줄씩, 엔진 보드는 y=0이 바닥이다. 엔진보다 높은 숨은 줄은 버린다. */
	private static void fillCells(GameSession session, String board) {
		if (board == null || board.length() < ROWS * GameSession.WIDTH) {
			throw new IllegalArgumentException("Legacy board is too short");
		}
		for (int row = 0; row < ROWS; row++) {
			int engineY = ROWS - 1 - row;
			if (engineY >= GameSession.HEIGHT) {
				continue;
			}
			for (int x = 0; x < GameSession.WIDTH; x++) {
				int value = board.charAt(row * GameSession.WIDTH + x) - '0';
				session.cells[engineY * GameSession.WIDTH + x] = shapeOfCell(value);
			}
		}
	}

	private static Tetrominoes shapeOfCell(int value) {
		if (value == 0) {
			return Tetrominoes.NO_SHAPE;
		}
		if (value == GARBAGE_VALUE) {
			return Tetrominoes.SQUARE_SHAPE;
		}
		if (value == PENTOMINO_VALUE) {
			return Tetrominoes.P5_P;
		}
		return shapeOfType(value - 1);
	}
}
