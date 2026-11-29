package kr.ac.jbnu.se.tetris;

import java.util.HashMap;
import java.util.Map;

import com.google.gson.annotations.SerializedName;

/**
 * 블록 종류. 세이브 파일과 협동 스냅샷에는 상수 이름이 아니라 저장 이름({@link #savedName()})을 기록한다.
 * {@code @SerializedName} 값과 생성자 인자는 항상 같아야 한다.
 */
public enum Tetrominoes {
	@SerializedName("NoShape")
	NO_SHAPE("NoShape"),
	@SerializedName("ZShape")
	Z_SHAPE("ZShape"),
	@SerializedName("SShape")
	S_SHAPE("SShape"),
	@SerializedName("LineShape")
	LINE_SHAPE("LineShape"),
	@SerializedName("TShape")
	T_SHAPE("TShape"),
	@SerializedName("SquareShape")
	SQUARE_SHAPE("SquareShape"),
	@SerializedName("LShape")
	L_SHAPE("LShape"),
	@SerializedName("MirroredLShape")
	MIRRORED_L_SHAPE("MirroredLShape"),
	@SerializedName("P5_P")
	P5_P("P5_P"),
	@SerializedName("P5_U")
	P5_U("P5_U"),
	@SerializedName("P5_V")
	P5_V("P5_V"),
	@SerializedName("P5_X")
	P5_X("P5_X"),
	@SerializedName("P5_F")
	P5_F("P5_F");

	private static final Map<String, Tetrominoes> BY_SAVED_NAME = new HashMap<>();

	static {
		for (Tetrominoes shape : values()) {
			BY_SAVED_NAME.put(shape.savedName, shape);
		}
	}

	private final String savedName;

	Tetrominoes(String savedName) {
		this.savedName = savedName;
	}

	public String savedName() {
		return savedName;
	}

	/** 저장 이름으로 블록을 찾는다. 모르는 이름이면 {@link IllegalArgumentException}. */
	public static Tetrominoes fromSavedName(String savedName) {
		Tetrominoes shape = BY_SAVED_NAME.get(savedName);
		if (shape == null) {
			throw new IllegalArgumentException("Unknown tetromino: " + savedName);
		}
		return shape;
	}
}
