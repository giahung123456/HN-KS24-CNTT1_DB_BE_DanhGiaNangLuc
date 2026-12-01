package vn.rikkei.cinemabox.common;

/** Ném ra khi trùng dữ liệu duy nhất (ví dụ email). GlobalExceptionHandler chuyển thành 409 CONFLICT. */
public class DuplicateException extends RuntimeException {

    public DuplicateException(String message) {
        super(message);
    }
}

