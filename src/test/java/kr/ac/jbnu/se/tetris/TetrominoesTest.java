package kr.ac.jbnu.se.tetris;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TetrominoesTest {

	/** 기존 세이브 파일에 기록된 이름. 상수 선언 순서와 같다. */
	private static final String[] SAVED_NAMES = { "NoShape", "ZShape", "SShape", "LineShape", "TShape",
			"SquareShape", "LShape", "MirroredLShape", "P5_P", "P5_U", "P5_V", "P5_X", "P5_F" };

	@Test
	void savedNamesStayCompatibleWithExistingSaves() {
		Gson gson = new Gson();
		Tetrominoes[] shapes = Tetrominoes.values();
		assertEquals(SAVED_NAMES.length, shapes.length);
		for (int i = 0; i < shapes.length; i++) {
			String json = "\"" + SAVED_NAMES[i] + "\"";
			assertEquals(SAVED_NAMES[i], shapes[i].savedName());
			assertEquals(shapes[i], Tetrominoes.fromSavedName(SAVED_NAMES[i]));
			assertEquals(json, gson.toJson(shapes[i]));
			assertEquals(shapes[i], gson.fromJson(json, Tetrominoes.class));
		}
	}

	@Test
	void unknownSavedNameIsRejected() {
		assertThrows(IllegalArgumentException.class, () -> Tetrominoes.fromSavedName("Unknown"));
	}
}
