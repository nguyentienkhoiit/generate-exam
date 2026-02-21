package com.khoinguyen.exam.exception;

public class ExceptionHelper {

    public static String getTrace(Throwable ex) {
        if (ex.getStackTrace() != null && ex.getStackTrace().length > 0) {
            StackTraceElement e = ex.getStackTrace()[0];
            return STR."\{e.getClassName()}:\{e.getLineNumber()}";
        }
        return null;
    }
}

