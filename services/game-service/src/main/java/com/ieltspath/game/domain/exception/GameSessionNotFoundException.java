package com.ieltspath.game.domain.exception;

import java.util.UUID;

public class GameSessionNotFoundException extends RuntimeException {
    public GameSessionNotFoundException(UUID id) { super("Không tìm thấy phiên chơi"); }
}
