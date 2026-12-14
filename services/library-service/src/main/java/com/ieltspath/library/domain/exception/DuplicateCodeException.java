package com.ieltspath.library.domain.exception;

public class DuplicateCodeException extends ContentDomainException {
    public DuplicateCodeException(String entityName, String code) {
        super("Dữ liệu đã tồn tại với mã '" + code + "'");
    }
}
